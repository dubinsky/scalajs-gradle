package org.podval.tools.node

import org.gradle.api.file.{DirectoryProperty, RegularFileProperty}
import org.gradle.api.provider.Property
import org.gradle.api.tasks.{Input, Internal, Optional}
import org.podval.tools.build.{RunnerTask, Version}
import java.io.File

trait NodeProjectTask extends RunnerTask:
  @Internal def getGradleUserHomeDir: Property[File]

  @Optional @Input def getVersion: Property[String]

  @Internal def getNodeProjectRoot: Property[File]

  // Captured at configuration for the download URL and install directory.
  // nodeSetup recomputes libc and architecture at execution when deciding whether a download is allowed.
  @Internal def getNodeClassifier: Property[String]

  // Directory the archive unpacks into. Computed lazily from the configured version and classifier.
  // Unset on FreeBSD and unsupported musl when no download is performed.
  @Internal def getInstallRoot: DirectoryProperty

  @Internal def getSystemNode: RegularFileProperty

  @Internal def getSystemNpm: RegularFileProperty

  final def rememberNodeClassifier(): Unit =
    Option(getNodeClassifier.getOrNull).foreach(NodeInstaller.rememberClassifier)

  final protected def systemNodeOption: Option[Node] =
    if getSystemNode.isPresent && getSystemNpm.isPresent then
      Some(Node(
        node = getSystemNode.get.getAsFile,
        npm = getSystemNpm.get.getAsFile
      ))
    else None

  final protected def installRootOption: Option[File] =
    if getInstallRoot.isPresent then Some(getInstallRoot.get.getAsFile)
    else None

  final def nodeProject: NodeProject =
    rememberNodeClassifier()
    NodeInstaller
      .getInstalled(
        version = Version(getVersion),
        gradleUserHomeDir = getGradleUserHomeDir.get,
        installRoot = installRootOption,
        systemInstallation = systemNodeOption,
        output = output
      )
      .nodeProject(
        root = getNodeProjectRoot.get,
        runner = runner
      )
