package org.podval.tools.node

import org.gradle.api.DefaultTask
import org.gradle.api.file.{ArchiveOperations, FileSystemOperations, RegularFileProperty}
import org.gradle.api.provider.ListProperty
import org.gradle.api.tasks.{Input, Internal, TaskAction}
import org.gradle.work.DisableCachingByDefault
import org.podval.tools.build.Version
import scala.jdk.CollectionConverters.ListHasAsScala
import javax.inject.Inject

// No Gradle outputs. The action reads and writes build/node/setup.stamp.
// An output on node_modules would skip Node resolution and fingerprint that tree.
@DisableCachingByDefault(because = "Installs Node.js and npm modules.")
abstract class NodeSetupTask extends DefaultTask with NodeProjectTask:
  @Input def getModules: ListProperty[String]

  // build/node/setup.stamp. Set during configuration so the action does not call getProject.
  @Internal def getSetupStamp: RegularFileProperty

  @Input def getDevModules: ListProperty[String]

  @Inject def getArchiveOperations: ArchiveOperations

  @Inject def getFileSystemOperations: FileSystemOperations

  @TaskAction def install(): Unit =
    rememberNodeClassifier()
    val version: Option[Version] = Version(getVersion)
    val systemNode: Option[Node] = NodeInstaller.resolveSystemNode(systemNodeOption)
    if !NodeInstaller.distributionSupported then
      NodeInstaller.requirePathNode(version, systemNode.isDefined, NodeInstaller.pathRequiredMessage)
    NodeInstaller
      .materialize(
        version = version,
        gradleUserHomeDir = getGradleUserHomeDir.get,
        installRoot = installRootOption,
        systemInstallation = systemNode,
        archiveOperations = getArchiveOperations,
        fileSystemOperations = getFileSystemOperations,
        output = output
      )
      .nodeProject(
        root = getNodeProjectRoot.get,
        runner = runner
      )
      .setUp(
        installModules = getModules.get.asScala.toList,
        devModules = getDevModules.get.asScala.toList,
        stampFile = getSetupStamp.get.getAsFile
      )
