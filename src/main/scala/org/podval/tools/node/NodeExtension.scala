package org.podval.tools.node

import org.gradle.api.Project
import org.gradle.api.execution.TaskExecutionGraph
import org.gradle.api.provider.{ListProperty, Property}
import org.gradle.api.tasks.TaskProvider
import org.podval.tools.build.Version
import org.podval.tools.util.{Extensions, Projects, Tasks}
import scala.jdk.CollectionConverters.{IterableHasAsScala, SeqHasAsJava}
import java.io.File
import javax.inject.Inject

object NodeExtension:
  def create(project: Project): NodeExtension = Extensions.create(project, "node", classOf[NodeExtension])

  private def nodeProjectRoot(project: Project): File = Projects.projectDir(project)

// Note: Gradle extensions must be abstract.
abstract class NodeExtension @Inject(project: Project):
  def getVersion: Property[String]

  def getModules: ListProperty[String]
  getModules.convention(List.empty.asJava)

  def getDevModules: ListProperty[String]
  getDevModules.convention(List.empty.asJava)

  private val setup: TaskProvider[NodeSetupTask] = Tasks.register(
    project,
    classOf[NodeSetupTask],
    "nodeSetup",
    "Installs Node.js and the npm modules requested by the node extension.",
    Tasks.buildGroup
  )

  private val gradleUserHomeDir: File = Projects.gradleUserHomeDir(project)
  private val nodeProjectRoot: File = NodeExtension.nodeProjectRoot(project)

  project.getTasks.withType(classOf[NodeProjectTask]).configureEach: (task: NodeProjectTask) =>
    if task.getName != setup.getName then task.dependsOn(setup)
    task.getGradleUserHomeDir.convention(gradleUserHomeDir)
    task.getVersion.convention(getVersion)
    task.getNodeProjectRoot.convention(nodeProjectRoot)
    NodeInstaller.prepare(project.getProviders)
    // FreeBSD has no distribution classifier. PATH node is resolved later if a download is not required.
    if NodeInstaller.distributionSupported then
      NodeInstaller.classifier.foreach(task.getNodeClassifier.set)
    task match
      case setupTask: NodeSetupTask =>
        setupTask.getSetupStamp.set(project.getLayout.getBuildDirectory.file("node/setup.stamp"))
      case _ => ()

  // Add the utility tasks.
  private def register[T <: NodeTask](
    commandName: String,
    taskClass: Class[T]
  ): TaskProvider[T] =
    Tasks.register(
      project,
      taskClass,
      commandName,
      s"Runs command supplied with the command line option '--$commandName-arguments' using '$commandName'.",
      Tasks.otherGroup
    )
  register("node", classOf[NodeTask.NodeRunTask])
  register("npm" , classOf[NodeTask.NpmRunTask ])

  // The extension properties are the convention. A value set on the task wins.
  setup.configure((task: NodeSetupTask) => task.getModules.convention(getModules))
  setup.configure: (task: NodeSetupTask) =>
    task.getDevModules.convention(getDevModules)

  // After every configure action, including `nodeSetup { version = "..." }`.
  // The task action still does not use the project.
  project.getGradle.getTaskGraph.whenReady((graph: TaskExecutionGraph) =>
    val tasks = graph.getAllTasks.asScala.filter(task => task.getProject eq project)
    tasks
      .find(_.getName == "nodeSetup")
      .foreach(task =>
        val setupTask: NodeSetupTask = task.asInstanceOf[NodeSetupTask]
        NodeInstaller.wireDistribution(
          project,
          Version(setupTask.getVersion),
          setupTask.getDistributionArchive,
          setupTask.getInstallRoot,
          setupTask.getSystemNode,
          setupTask.getSystemNpm
        )
      )
    // Copy argument text into a field the configuration cache restores. The Property is rebuilt from it.
    tasks
      .filter(task => task.getName == "node" || task.getName == "npm")
      .foreach(task =>
        val nodeTask: NodeTask = task.asInstanceOf[NodeTask]
        nodeTask.rememberArguments(nodeTask.getArguments.get)
      )
  )
