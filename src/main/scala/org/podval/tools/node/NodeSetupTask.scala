package org.podval.tools.node

import org.gradle.api.DefaultTask
import org.gradle.api.provider.ListProperty
import org.gradle.api.tasks.{Input, TaskAction}
import org.gradle.work.DisableCachingByDefault
import org.podval.tools.build.Version
import org.podval.tools.util.{Files, Projects}
import scala.jdk.CollectionConverters.ListHasAsScala

// No Gradle outputs. The action reads and writes build/node/setup.stamp.
// An output on node_modules would skip Node resolution and fingerprint that tree.
@DisableCachingByDefault(because = "Installs Node.js and npm modules.")
abstract class NodeSetupTask extends DefaultTask with NodeProjectTask:
  @Input def getModules: ListProperty[String]

  @Input def getDevModules: ListProperty[String]

  @TaskAction def install(): Unit = NodeInstaller
    .getInstalledOrInstall(
      version = Version(getVersion),
      project = getProject,
      output = output
    )
    .nodeProject(
      root = getNodeProjectRoot.get,
      runner = runner
    )
    .setUp(
      installModules = getModules.get.asScala.toList,
      devModules = getDevModules.get.asScala.toList,
      stampFile = Files.file(Projects.buildDirectoryFile(getProject), "node", "setup.stamp")
    )
