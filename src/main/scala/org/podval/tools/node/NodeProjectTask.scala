package org.podval.tools.node

import org.gradle.api.provider.Property
import org.gradle.api.tasks.{Input, Internal, Optional}
import org.podval.tools.build.{RunnerTask, Version}
import java.io.File

trait NodeProjectTask extends RunnerTask:
  @Internal def getGradleUserHomeDir: Property[File]

  @Optional @Input def getVersion: Property[String]

  @Internal def getNodeProjectRoot: Property[File]

  // Captured at configuration. Execution does not recompute os.arch or uname.
  @Internal def getNodeClassifier: Property[String]

  final def rememberNodeClassifier(): Unit =
    Option(getNodeClassifier.getOrNull).foreach(NodeInstaller.rememberClassifier)

  final def nodeProject: NodeProject =
    rememberNodeClassifier()
    NodeInstaller
    .getInstalled(
      version = Version(getVersion),
      gradleUserHomeDir = getGradleUserHomeDir.get,
      output = output
    )
    .nodeProject(
      root = getNodeProjectRoot.get,
      runner = runner
    )

