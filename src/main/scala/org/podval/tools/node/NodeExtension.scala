package org.podval.tools.node

import org.gradle.api.{Project, Transformer}
import org.gradle.api.file.{Directory, RegularFile}
import org.gradle.api.provider.{ListProperty, Property, Provider}
import org.gradle.api.tasks.TaskProvider
import org.podval.tools.build.Version
import org.podval.tools.util.{Extensions, Projects, Tasks}
import scala.jdk.CollectionConverters.SeqHasAsJava
import java.io.File
import javax.inject.Inject

object NodeExtension:
  def create(project: Project): NodeExtension = Extensions.create(project, "node", classOf[NodeExtension])

  private def nodeProjectRoot(project: Project): File = Projects.projectDir(project)

  // Named Transformers so Gradle's configuration cache can reload lazy provider chains on reuse.
  private object VersionExtractor extends Transformer[Provider[String], NodeSetupTask]:
    override def transform(setup: NodeSetupTask): Provider[String] = setup.getVersion

  private object ClassifierExtractor extends Transformer[Provider[String], NodeSetupTask]:
    override def transform(setup: NodeSetupTask): Provider[String] = setup.getNodeClassifier

  private object InstallRootExtractor extends Transformer[Provider[Directory], NodeSetupTask]:
    override def transform(setup: NodeSetupTask): Provider[Directory] = setup.getInstallRoot

  private object SystemNodeExtractor extends Transformer[Provider[RegularFile], NodeSetupTask]:
    override def transform(setup: NodeSetupTask): Provider[RegularFile] = setup.getSystemNode

  private object SystemNpmExtractor extends Transformer[Provider[RegularFile], NodeSetupTask]:
    override def transform(setup: NodeSetupTask): Provider[RegularFile] = setup.getSystemNpm

  private final class InstallRootFileTransformer(
    gradleUserHomeDir: File,
    classifier: Option[String]
  ) extends Transformer[File, String]:
    override def transform(rawVersion: String): File =
      val effective: Version = Option(rawVersion)
        .map(_.trim)
        .filter(_.nonEmpty)
        .map(Version(_))
        .getOrElse(NodeInstaller.versionDefault)
      NodeInstaller.installationRootFor(gradleUserHomeDir, effective, classifier)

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
  private lazy val platform: NodePlatform = NodeInstaller.detectPlatform(project.getProviders)

  project.getTasks.withType(classOf[NodeProjectTask]).configureEach: (task: NodeProjectTask) =>
    task.getGradleUserHomeDir.convention(gradleUserHomeDir)
    task.getNodeProjectRoot.convention(nodeProjectRoot)
    task match
      case setupTask: NodeSetupTask =>
        // The extension properties are the convention. A value set on the task wins.
        setupTask.getVersion.convention(getVersion)
        setupTask.getModules.convention(getModules)
        setupTask.getDevModules.convention(getDevModules)
        setupTask.getSetupStamp.set(project.getLayout.getBuildDirectory.file("node/setup.stamp"))
        val detected: NodePlatform = platform
        // FreeBSD and unsupported musl have no distribution classifier. PATH node is resolved later if a download is not required.
        detected.classifier.foreach(setupTask.getNodeClassifier.set)
        detected.pathNode.foreach { (node, npm) =>
          setupTask.getSystemNode.set(node)
          setupTask.getSystemNpm.set(npm)
        }
        if detected.distributionSupported then
          setupTask.getInstallRoot.fileProvider(
            setupTask.getVersion
              .orElse("")
              .map(NodeExtension.InstallRootFileTransformer(gradleUserHomeDir, detected.classifier))
          )
      case _ =>
        task.dependsOn(setup)
        task.getVersion.convention(setup.flatMap(NodeExtension.VersionExtractor))
        task.getNodeClassifier.convention(setup.flatMap(NodeExtension.ClassifierExtractor))
        task.getInstallRoot.convention(setup.flatMap(NodeExtension.InstallRootExtractor))
        task.getSystemNode.convention(setup.flatMap(NodeExtension.SystemNodeExtractor))
        task.getSystemNpm.convention(setup.flatMap(NodeExtension.SystemNpmExtractor))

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
