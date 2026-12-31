package org.podval.tools.backend

import org.gradle.api.Project
import org.gradle.api.file.SourceDirectorySet
import org.gradle.api.plugins.scala.ScalaPluginExtension
import org.gradle.api.plugins.jvm.internal.JvmPluginServices
import org.gradle.api.tasks.{ScalaSourceDirectorySet, SourceSet}
import org.podval.tools.build.{Backend, ScalaBinaryVersion, ScalaLibrary, ScalaVersion, Version}
import org.podval.tools.nonjvm.ScalaCompiles
import org.podval.tools.util.{Extensions, Strings}
import java.io.File

final class SingleBackendProject(
  project: Project,
  jvmPluginServices: JvmPluginServices,
  backend: Backend,
  sharedProjects: Set[SharedProject]
) extends SingleProject(
  project
):
  override def announcement: String =
    val sharedString: String = if sharedProjects.isEmpty then "" else s" [+${Strings.toString(sharedProjects, _.name)}]"
    s"using Scala backend ${backend.name}$sharedString"

  private lazy val isRunningInIntelliJ: Boolean = IntelliJIdea.runningIn(project.getProviders)

  override def apply(): Unit =
    // Create extension.
    BackendExtension.create(project, backend, isRunningInIntelliJ)

    // Apply the backend.
    backend.apply(project, jvmPluginServices, isRunningInIntelliJ)
    backend.registerTasks(project)

    // Publication ids only. maven-publish can still setArtifactId from afterEvaluate.
    // Jar names are not applied here: Gradle 9.8.1 freezes a project-dependency File
    // before this listener runs.
    project.getGradle.projectsEvaluated(_ => configurePublishedCoordinates())
  
  override def afterEvaluate(): Unit =
    // Register backend dependencies before a build-script afterEvaluate can resolve
    // runtimeClasspath. The withDependencies action selects them from the Scala version
    // at resolution, so that afterEvaluate can still change scala.scalaVersion.
    registerBackendDependencies()
    // Version work first, then jar names. Both run in the next NotifyAfterEvaluate batch,
    // after a build-script afterEvaluate on this project that can still set scala.scalaVersion.
    // recheckScalaLibrary belongs in the version-work callback: dependencies {} may already
    // have cached the library, and jar naming reads getScalaLibrary.
    // Jar names stay before state.configured(), so a project dependency freezes the suffixed name.
    // backend.afterEvaluate runs only here, so compiler plugins and Native resolution rules
    // are configured once.
    project.afterEvaluate(_ => configureVersionWork())
    project.afterEvaluate(_ => configureJarArtifacts())

  private def registerBackendDependencies(): Unit =
    val extension: BackendExtension = BackendExtension.get(project)
    backend.registerDependencies(
      project,
      pluginScalaLibrary = extension.getPluginScalaLibrary,
      projectScalaLibrary = () => currentScalaLibrary(),
      onSelected = version => selectedDependencyVersion = Some(version)
    )

  private var selectedDependencyVersion: Option[String] = None

  private def currentScalaLibrary(): ScalaLibrary =
    val version: String = Extensions.findByType(project, classOf[ScalaPluginExtension])
      .flatMap(extension => Option(extension.getScalaVersion.getOrNull))
      .filter(_.nonEmpty)
      .getOrElse(error("Scala version is not set"))
    ScalaLibrary.fromScalaVersion(ScalaVersion(Version(version)))

  private def configureVersionWork(): Unit =
    val extension: BackendExtension = BackendExtension.get(project)
    extension.recheckScalaLibrary()
    selectedDependencyVersion.foreach: selected =>
      val current: String = currentScalaLibrary().scalaVersion.toString
      require(
        selected == current,
        s"Scala version changed from $selected to $current after backend dependencies were selected."
      )

    sharedProjects.map(_.project).foreach(addSharedSources)
    val projectScalaLibrary = extension.getScalaLibrary
    // Scan this project's Scala version. Shared copies attach matching sibling roots after this
    // when the share is evaluated later.
    addVersionSpecificSourcesNow(projectScalaLibrary.scalaVersion)
    ScalaCompiles.configureJavaOutputVersion(
      project,
      scala3LibraryCompiledByScala3 = projectScalaLibrary.scalaVersion.binaryVersion match
        case ScalaBinaryVersion.Scala3WithScala3Library => true
        case _ => false
    )
    backend.afterEvaluate(
      project,
      projectScalaLibrary = projectScalaLibrary,
      pluginScalaLibrary  = extension.getPluginScalaLibrary
    )

  private def configureJarArtifacts(): Unit =
    backend.configureJarArtifacts(project, artifactSuffix())

  private def configurePublishedCoordinates(): Unit =
    // The jar listener already finalized useArtifactSuffix. Do not configure jars here.
    backend.configurePublishedCoordinates(project, artifactSuffix())

  private def artifactSuffix(): String =
    val extension: BackendExtension = BackendExtension.get(project)
    backend.jarArtifactSuffix(
      extension.getScalaLibrary,
      useArtifactSuffix = extension.getUseArtifactSuffix.get
    )

  private def addSharedSources(shared: Project): Unit =
    def sharedDirectories(
      sourceSetGetter: Project => SourceSet,
      directorySetGetter: SourceSet => SourceDirectorySet
    ): Seq[File] =
      IntelliJSharedSources.directories(directorySetGetter(sourceSetGetter(shared)))

    def add(): Unit = addSources: (sourceSetGetter, _, directorySetGetter) =>
      sharedDirectories(sourceSetGetter, directorySetGetter)
        .filterNot(SingleBackendProject.isVersionSpecific)

    def attach(): Unit =
      def addAndScan(): Unit =
        add()
        // Shared version-specific roots stay on the share. This backend adds the siblings
        // that match its own Scala version, including a share that has resources-3 and no
        // plain resources directory.
        addVersionSpecificSourcesNow(
          BackendExtension.get(project).getScalaLibrary.scalaVersion,
          (sourceSetGetter, directorySetGetter) =>
            sharedDirectories(sourceSetGetter, directorySetGetter)
              .filter(SingleBackendProject.isVersionSpecific)
              .flatMap(directory => Option(directory.getParentFile))
              .distinct
        )
      if !isRunningInIntelliJ then addAndScan()
      else IntelliJSharedSources.defer(project, shared, sharedSourceAttachments(shared))

    // afterEvaluate throws once the project is evaluated.
    // The parent, and a share included before this backend, are already evaluated.
    if shared.getState.getExecuted then attach()
    else shared.afterEvaluate(_ => attach())

object SingleBackendProject:
  // A shared directory such as scala-common is an ordinary shared root.
  // scala-3 and scala-2.13 stay version-specific even when they do not match this project.
  private[podval] def isVersionSpecific(directory: File): Boolean =
    versionSuffix(directory.getName).exists(isVersionSuffix)

  private def versionSuffix(name: String): Option[String] =
    Strings.detectPrefix(name, "scala-").orElse(Strings.detectPrefix(name, "resources-"))

  private def isVersionSuffix(suffix: String): Boolean =
    suffix.nonEmpty && suffix.split("\\.", -1).forall: segment =>
      segment.nonEmpty && segment.head.isDigit
