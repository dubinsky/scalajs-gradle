package org.podval.tools.backend

import org.gradle.api.Project
import org.gradle.api.plugins.jvm.internal.JvmPluginServices
import org.gradle.api.tasks.SourceTask
import org.gradle.api.tasks.bundling.AbstractArchiveTask
import org.gradle.api.tasks.testing.Test
import org.gradle.language.jvm.tasks.ProcessResources
import org.podval.tools.build.{Backend, ScalaVersion}
import org.podval.tools.util.{Projects, Strings, Tasks}
import scala.jdk.CollectionConverters.MapHasAsScala

object MixedProject:
  private val sharedSourceRoot: String = "shared"

  private def backendBySourceRoot(sourceRoot: String): Option[Backend] = Backend
    .all
    .find(_.sourceRoot == sourceRoot)

  private def includedChildDirectoryNames(project: Project): Set[String] =
    project.getChildProjects.asScala.values.map(Projects.projectDirName).toSet

  def apply(
    project: Project,
    jvmPluginServices: JvmPluginServices
  ): Option[MixedProject] =
    // Included child projects only. A directory Gradle never included is not a backend or a share.
    val (backends: Set[Backend], sharedSourceRoots: Set[String]) = includedChildDirectoryNames(project)
      .map(sourceRoot => sourceRoot -> backendBySourceRoot(sourceRoot))
      .partitionMap:
        case (_, Some(backend)) => Left(backend)
        case (sourceRoot, None) => Right(sourceRoot)

    Option.when(backends.nonEmpty)(new MixedProject(
      project,
      jvmPluginServices,
      backends = backends,
      sharedSourceRoots = sharedSourceRoots
    ))

final class MixedProject private(
  project: Project,
  jvmPluginServices: JvmPluginServices,
  backends: Set[Backend],
  sharedSourceRoots: Set[String]
) extends BackendProject(project):
  require(backends.nonEmpty)

  private lazy val sharedSelf: Option[SharedProject] = Option.when(srcDirectory.exists)(SharedProject(
    project,
    Backend.all
  ))

  private val sharedProjects: Set[SharedProject] = sharedSourceRoots.flatMap: (sourceRoot: String) =>
    import MixedProject.sharedSourceRoot
    Option
      .when(sourceRoot == sharedSourceRoot):
        Backend.all
      .orElse:
        def error(message: String): Nothing = this.error(s"shared source root '$sourceRoot': $message")
        val backendNames: Array[String] = Strings.dropPrefixIfPresent(sourceRoot, s"$sharedSourceRoot-").split("-", -1)
        val backendsSeq: Seq[Backend] = backendNames.toSeq.flatMap(MixedProject.backendBySourceRoot)
        Option.when(backendsSeq.length == backendNames.length):
          val backends: Set[Backend] = backendsSeq.toSet
          if backends.size != backendNames.length then error(s"duplicate backend names")
          if backends.size == Backend.all.size then error(s"code shared between all the backends belongs in '$sharedSourceRoot'")
          if backends.size == 1 then error(s"code specific to the '${backends.head.name}' backend belongs in '${backends.head.sourceRoot}'")
          backends
      .map:
        SharedProject(
          project = findSubProject(sourceRoot),
          _
        )

  // Verify that there are no duplicate backends among the shared projects.
  sharedProjects
    .groupBy(_.backends)
    .filterNot(_._2.size == 1)
    .foreach:
      case (backends: Set[Backend], projects: Set[SharedProject]) =>
        error(s"""duplicate shared directories for backends
               |${Strings.toString(backends, _.sourceRoot)}
               |${Strings.toString(projects, _.name)}
               |""".stripMargin)

  private val singleBackendProjects: Set[SingleBackendProject] = backends.map: (backend: Backend) =>
    SingleBackendProject(
      project = findSubProject(backend.sourceRoot),
      jvmPluginServices,
      backend,
      sharedProjects = (sharedProjects ++ sharedSelf.toSet).filter(_.backends.contains(backend))
    )

  private def findSubProject(sourceRoot: String): Project = Projects
    .findSubProject(project, sourceRoot)
    .getOrElse(error(s"subproject '$sourceRoot' must be included in 'settings.gradle'"))

  private def subProjects: Set[SingleProject] = singleBackendProjects ++ sharedProjects

  def findSubProject(project: Project): Option[SingleProject] = subProjects.find(_.is(project))
  
  override def announcement: String = s"using Scala backends ${Strings.toString(backends, _.name)}"

  override def apply(): Unit =
    // The root has no single backend. This extension carries useArtifactSuffix for the backend projects.
    UseArtifactSuffix.create(project)

    // Disable tasks. ProcessResources extends Copy, and Test extends AbstractTestTask,
    // so neither is covered by SourceTask or AbstractArchiveTask.
    Set(
      classOf[SourceTask],
      classOf[AbstractArchiveTask],
      classOf[ProcessResources],
      classOf[Test]
    )
      .foreach(Tasks.disable(project, _))

    // Apply plugin to subprojects.
    subProjects.map(_.project).foreach(Projects.applyPlugin(_, classOf[BackendPlugin]))

  override def afterEvaluate(): Unit =
    // Next NotifyAfterEvaluate batch: a parent build-script afterEvaluate can still set
    // scala.scalaVersion. Children inherit that version as an explicit value before
    // the child build script, and through a lazy convention until that value is set.
    project.afterEvaluate(_ => configureSharedSources())

  private def configureSharedSources(): Unit =
    val scalaVersion: ScalaVersion = getScalaVersionFromScalaExtension
    // This callback runs after the parent's build-script afterEvaluate.
    // Attach scala-3 under the parent's own src before children copy those directories.
    sharedSelf.foreach(_.addVersionSpecificSourcesNow(scalaVersion))
    // Shared projects keep the parent Scala version. Each backend scans its own version.
    // afterEvaluate throws once the shared project is evaluated, which happens first
    // when the parent calls evaluationDependsOnChildren().
    sharedProjects.foreach: shared =>
      if shared.project.getState.getExecuted then shared.addVersionSpecificSourcesNow(scalaVersion)
      else shared.addVersionSpecificSources(scalaVersion)
