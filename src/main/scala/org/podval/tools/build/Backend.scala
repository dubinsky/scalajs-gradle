package org.podval.tools.build

import org.gradle.api.plugins.jvm.internal.JvmPluginServices
import org.gradle.api.{Project, Task as GTask}
import org.gradle.api.tasks.TaskProvider
import org.podval.tools.util.{Configurations, Tasks}
import scala.jdk.CollectionConverters.SeqHasAsJava

object Backend:
  trait Task[B <: Backend] extends GTask

  val property: String = "org.podval.tools.backend"

  lazy val all: Set[Backend] = Set(
    org.podval.tools.jvm.JvmBackend,
    org.podval.tools.scalajs.ScalaJSBackend,
    org.podval.tools.scalanative.ScalaNativeBackend
  )

  // Case-insensitive match on the backend name or its source root.
  def parse(backendName: String): Option[Backend] =
    val normalized: String = backendName.toLowerCase
    all.find(backend =>
      normalized == backend.name.toLowerCase ||
      normalized == backend.sourceRoot.toLowerCase
    )

abstract class Backend(
  val name: String,
  val sourceRoot: String,
  val artifactSuffix: Option[String],
  val testsCanNotBeForked: Boolean,
  val expandClasspathForTestEnvironment: Boolean
) derives CanEqual:
  final override def toString: String = name

  final def fullName: String = s"$name ($sourceRoot)"

  protected type TestTaskType <: TestTask[this.type]
  protected def testTaskClass: Class[TestTaskType]

  def apply(
    project: Project,
    jvmPluginServices: JvmPluginServices,
    isRunningInIntelliJ: Boolean
  ): Unit =
    OutputTask.configureTasks(project, isRunningInIntelliJ)
    TestTask.configureTasks(project, testTaskClass, testsCanNotBeForked)

  // Jar names are applied from a follow-up afterEvaluate.
  // A build-script afterEvaluate on this project can still set useArtifactSuffix,
  // and the name is in place before Gradle freezes a project-dependency File.
  // Publication ids stay on projectsEvaluated: a later afterEvaluate can still setArtifactId.
  def jarArtifactSuffix(
    projectScalaLibrary: ScalaLibrary,
    useArtifactSuffix: Boolean
  ): String =
    if useArtifactSuffix then Artifact.suffix(this, projectScalaLibrary) else ""

  def configureJarArtifacts(project: Project, artifactSuffix: String): Unit =
    JarTask.configureJarTask(project, artifactSuffix)

  def configurePublishedCoordinates(project: Project, artifactSuffix: String): Unit =
    Artifact.configureMavenPublications(
      project,
      project.getName,
      artifactSuffix
    )

  def afterEvaluate(
    project: Project,
    projectScalaLibrary: ScalaLibrary,
    pluginScalaLibrary: ScalaLibrary
  ): Unit =
    val scala3: Boolean = projectScalaLibrary.scalaVersion.binaryVersion.isScala3
    Tasks.configureEach(
      project,
      classOf[TestTask[?]],
      (task: TestTask[?]) => task.getScala3.set(scala3)
    )

  // Dependencies are registered separately, so a build-script afterEvaluate can still
  // change scala.scalaVersion before the configurations resolve.
  def registerDependencies(
    project: Project,
    pluginScalaLibrary: ScalaLibrary,
    projectScalaLibrary: () => ScalaLibrary,
    onSelected: String => Unit
  ): Unit =
    // Do not read implementation here. That can fix the Scala library before a
    // build-script afterEvaluate changes scala.scalaVersion.
    // The provider runs when the configuration is observed. It reads declared
    // dependencies on the public configuration and its parents, not on the side
    // configuration that holds the provider.
    dependencyConfigurationNames(project).foreach: configurationName =>
      // Reading a configuration from its own addAllLater provider is circular.
      // The provider lives on a side configuration that the public one extends,
      // and it reads declared dependencies on that public configuration and its parents.
      val side = project.getConfigurations.maybeCreate(
        Configurations.backendDependenciesPrefix + configurationName
      )
      side.setCanBeConsumed(false)
      side.setCanBeResolved(false)
      Configurations.configuration(project, configurationName).extendsFrom(side)
      side.getDependencies.addAllLater(project.provider[java.lang.Iterable[org.gradle.api.artifacts.Dependency]]: () =>
        val library: ScalaLibrary = projectScalaLibrary()
        onSelected(library.scalaVersion.toString)
        requirements(project, library, pluginScalaLibrary)
          .filter(_.appliesTo(configurationName))
          .flatMap(_.missing(project, library))
          .asJava
      )

  protected def dependencyConfigurationNames(project: Project): Seq[String]

  protected def requirements(
    project: Project,
    projectScalaLibrary: ScalaLibrary,
    pluginScalaLibrary: ScalaLibrary
  ): Seq[DependencyRequirement.Many]

  def registerTasks(project: Project): Unit

  final protected def registerTask[T <: Backend.Task[this.type]](
    project: Project,
    taskClass: Class[T],
    taskName: String,
    before: String,
    after: String,
    group: String,
    dependsOn: Option[TaskProvider[?]] = None,
    replace: Boolean = false
  ): TaskProvider[T] = Tasks.register(
    project,
    taskClass,
    taskName,
    description = s"$before $name code$after.",
    group,
    dependsOn,
    replace
  )

  final protected def registerTestTask(
    project: Project,
    dependsOn: Option[TaskProvider[?]] = None
  ): TaskProvider[TestTaskType] =
    val provider: TaskProvider[TestTaskType] = registerTask(
      project,
      taskClass = testTaskClass,
      taskName = Tasks.testTaskName(project),
      before = "Tests",
      after = " using sbt frameworks",
      group = Tasks.verificationGroup,
      dependsOn = dependsOn,
      // Replace 'test' task.
      replace = true
    )
    provider.configure((task: TestTaskType) =>
      task.getTestsCanNotBeForked.set(testsCanNotBeForked)
    )
    provider
