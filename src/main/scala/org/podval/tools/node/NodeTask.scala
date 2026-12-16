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
  // A concrete Property: Gradle does not inject an abstract getter on this Scala class.
  // ObjectFactory is injected. Task.getProject() is not available when the configuration cache runs the task.
  @Inject def getObjectFactory: ObjectFactory

  private lazy val argumentsProperty: Property[String] =
    val property: Property[String] = getObjectFactory.property(classOf[String])
    property.convention("")
    property

  @Input def getArguments: Property[String] = argumentsProperty

  final protected def argumentsList: List[String] = getArguments.get.split(" ").toList

object NodeTask:
  @DisableCachingByDefault(because = "Runs a node command.")
  abstract class NodeRunTask extends NodeTask:
    @TaskAction final def execute(): Unit = nodeProject.node(argumentsList, log = true)

    @org.gradle.api.tasks.options.Option(
      option = "node-arguments",
      description = "The command to execute with 'node'."
    )
    def setArguments(arguments: String): Unit = getArguments.set(arguments)

  @DisableCachingByDefault(because = "Runs an npm command.")
  abstract class NpmRunTask extends NodeTask:
    @TaskAction final def execute(): Unit = nodeProject.npm(argumentsList, log = true)

    @org.gradle.api.tasks.options.Option(
      option = "npm-arguments",
      description = "The command to execute with 'npm'."
    )
    def setArguments(arguments: String): Unit = getArguments.set(arguments)
