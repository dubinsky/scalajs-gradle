package org.podval.tools.node

import org.gradle.api.DefaultTask
import org.gradle.api.model.ObjectFactory
import org.gradle.api.provider.Property
import org.gradle.api.tasks.{Input, TaskAction}
import org.gradle.work.DisableCachingByDefault
import javax.inject.Inject

@DisableCachingByDefault(because = "Abstract superclass of the node and npm tasks.")
abstract class NodeTask extends DefaultTask with NodeProjectTask:
  // setArguments() can not be declared here, and is instead declared in subclasses,
  // since it is annotated - and annotation arguments must be constant...
  // Gradle does not inject an abstract Property getter on this Scala class.
  // argumentsText is restored by the configuration cache; the Property is rebuilt from it.
  private var argumentsText: String = ""

  @Inject def getObjectFactory: ObjectFactory

  private lazy val argumentsProperty: Property[String] =
    val property: Property[String] = getObjectFactory.property(classOf[String])
    property.set(argumentsText)
    property

  @Input def getArguments: Property[String] = argumentsProperty

  final def rememberArguments(arguments: String): Unit =
    argumentsText = arguments
    getArguments.set(arguments)

  final protected def argumentsList: List[String] =
    NodeTask.splitArguments(getArguments.get)

object NodeTask:
  private[node] def splitArguments(arguments: String): List[String] =
    arguments.split(" ").toList.filter(_.nonEmpty)
  @DisableCachingByDefault(because = "Runs a node command.")
  abstract class NodeRunTask extends NodeTask:
    @TaskAction final def execute(): Unit = nodeProject.node(argumentsList, log = true)

    @org.gradle.api.tasks.options.Option(
      option = "node-arguments",
      description = "The command to execute with 'node'."
    )
    def setArguments(arguments: String): Unit = rememberArguments(arguments)

  @DisableCachingByDefault(because = "Runs an npm command.")
  abstract class NpmRunTask extends NodeTask:
    @TaskAction final def execute(): Unit = nodeProject.npm(argumentsList, log = true)

    @org.gradle.api.tasks.options.Option(
      option = "npm-arguments",
      description = "The command to execute with 'npm'."
    )
    def setArguments(arguments: String): Unit = rememberArguments(arguments)
