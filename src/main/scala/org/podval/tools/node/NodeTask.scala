package org.podval.tools.node

import org.gradle.api.DefaultTask
import org.gradle.api.provider.Property
import org.gradle.api.tasks.{Input, Optional, TaskAction}
import org.gradle.api.tasks.options.Option as CliOption
import org.gradle.work.DisableCachingByDefault
import org.podval.tools.util.Strings

@DisableCachingByDefault(because = "Abstract superclass of the node and npm tasks.")
abstract class NodeTask extends DefaultTask with NodeProjectTask:
  @Input @Optional def getArguments: Property[String]
  getArguments.convention("")

  final protected def argumentsList: List[String] =
    NodeTask.splitArguments(getArguments.get)

object NodeTask:
  private[node] def splitArguments(arguments: String): List[String] =
    Strings.splitCommandLine(arguments).toList

  @DisableCachingByDefault(because = "Runs a node command.")
  abstract class NodeRunTask extends NodeTask:
    @TaskAction final def execute(): Unit = nodeProject.node(argumentsList, log = true)

    @CliOption(
      option = "node-arguments",
      description = "The command to execute with 'node'."
    )
    def setArgumentsOption(arguments: String): Unit = getArguments.set(arguments)

  @DisableCachingByDefault(because = "Runs an npm command.")
  abstract class NpmRunTask extends NodeTask:
    @TaskAction final def execute(): Unit = nodeProject.npm(argumentsList, log = true)

    @CliOption(
      option = "npm-arguments",
      description = "The command to execute with 'npm'."
    )
    def setArgumentsOption(arguments: String): Unit = getArguments.set(arguments)
