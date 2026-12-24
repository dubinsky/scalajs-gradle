package org.podval.tools.node

import org.gradle.api.DefaultTask
import org.gradle.api.file.{ArchiveOperations, DirectoryProperty, FileSystemOperations, RegularFileProperty}
import org.gradle.api.provider.ListProperty
import org.gradle.api.tasks.{Input, InputFile, Internal, Optional, PathSensitive, PathSensitivity, TaskAction}
import org.gradle.work.DisableCachingByDefault
import org.podval.tools.build.Version
import scala.jdk.CollectionConverters.ListHasAsScala
import java.io.File
import javax.inject.Inject

// No Gradle outputs. The action reads and writes build/node/setup.stamp.
// An output on node_modules would skip Node resolution and fingerprint that tree.
@DisableCachingByDefault(because = "Installs Node.js and npm modules.")
abstract class NodeSetupTask extends DefaultTask with NodeProjectTask:
  @Input def getModules: ListProperty[String]

  // Resolved during configuration, including when node is already on PATH, so execution can unpack it
  // if that node is gone. The file is an input: deleting it from the Gradle cache reruns the task.
  // FreeBSD leaves this unset when PATH already has node and npm.
  @Optional
  @InputFile
  @PathSensitive(PathSensitivity.ABSOLUTE)
  def getDistributionArchive: RegularFileProperty

  // Directory the archive unpacks into. Computed with the configuration-time classifier.
  // Unset on FreeBSD when the distribution is not resolved.
  @Internal def getInstallRoot: DirectoryProperty

  @Internal def getSystemNode: RegularFileProperty

  @Internal def getSystemNpm: RegularFileProperty

  // build/node/setup.stamp. Set during configuration so the action does not call getProject.
  @Internal def getSetupStamp: RegularFileProperty

  @Input def getDevModules: ListProperty[String]

  @Inject def getArchiveOperations: ArchiveOperations

  @Inject def getFileSystemOperations: FileSystemOperations

  @TaskAction def install(): Unit =
    rememberNodeClassifier()
    val archive: Option[File] =
      if getDistributionArchive.isPresent
      then Some(getDistributionArchive.get.getAsFile)
      else None
    val systemNode: Option[Node] =
      if getSystemNode.isPresent && getSystemNpm.isPresent then
        Some(Node(
          node = getSystemNode.get.getAsFile,
          npm = getSystemNpm.get.getAsFile
        ))
      else None
    val installRoot: File =
      if getInstallRoot.isPresent then getInstallRoot.get.getAsFile
      else File(getGradleUserHomeDir.get, NodeInstaller.cacheDirectory)
    NodeInstaller
      .materialize(
        version = Version(getVersion),
        gradleUserHomeDir = getGradleUserHomeDir.get,
        installRoot = installRoot,
        systemNode = systemNode,
        archive = archive,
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
