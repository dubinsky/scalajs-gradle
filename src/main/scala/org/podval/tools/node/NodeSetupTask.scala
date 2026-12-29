package org.podval.tools.node

import org.gradle.api.DefaultTask
import org.gradle.api.file.{ArchiveOperations, DirectoryProperty, FileSystemOperations, RegularFileProperty}
import org.gradle.api.provider.ListProperty
import org.gradle.api.tasks.{Input, Internal, TaskAction}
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

  // Directory the archive unpacks into. Computed with the configuration-time classifier.
  // Unset when PATH node is used or on FreeBSD when no download is performed.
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
    val systemNode: Option[Node] =
      if getSystemNode.isPresent && getSystemNpm.isPresent then
        Some(Node(
          node = getSystemNode.get.getAsFile,
          npm = getSystemNpm.get.getAsFile
        ))
      else None
    val installRoot: Option[File] =
      if getInstallRoot.isPresent then Some(getInstallRoot.get.getAsFile)
      else None
    NodeInstaller
      .materialize(
        version = Version(getVersion),
        gradleUserHomeDir = getGradleUserHomeDir.get,
        installRoot = installRoot,
        systemNode = systemNode,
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
