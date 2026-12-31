package org.podval.tools.build

import org.gradle.api.artifacts.Configuration
import org.gradle.api.{GradleException, Project}
import org.podval.tools.util.Configurations

final class DependencyRequirement(
  dependency: JvmDependency,
  version: Version
):
  def notation(scalaLibrary: ScalaLibrary): String = dependency
    .withVersion(scalaLibrary = scalaLibrary, version = version)
    .dependencyNotation

  def declaredAs(declared: org.gradle.api.artifacts.Dependency): Boolean =
    val named: Boolean =
      declared.getName == dependency.artifact || declared.getName.startsWith(s"${dependency.artifact}_")
    // scala3-library_3 is the JVM library. The Scala.js artifact is scala3-library_sjs1_3.
    declared.getGroup == dependency.group &&
      named &&
      dependency.backendSuffix.forall(suffix => declared.getName.contains(s"_$suffix"))

  def apply(
    project: Project,
    configuration: Configuration,
    scalaLibrary: ScalaLibrary
  ): DependencyVersion = dependency.findInConfiguration(configuration).getOrElse:
    val dependencyNotation: String = dependency
      .withVersion(
        scalaLibrary = scalaLibrary,
        version = version
      )
      .dependencyNotation
    val what: String = s"dependency '$dependencyNotation' to configuration '${project.getName}.${configuration.getName}': ${dependency.name}."
    project.getLogger.info("Adding {}", Array[AnyRef](what)*)
    Configurations.addDependency(project, configuration.getName, dependencyNotation)
    dependency.findInConfiguration(configuration).getOrElse(throw GradleException(s"Failed to add $what"))

object DependencyRequirement:
  // Arrays are used all the way to here for Scala 2.12 compatibility :(
  final class Many(
    requirements: Array[DependencyRequirement],
    scalaLibrary: ScalaLibrary,
    configurationName: String
  ):
    def configuration: String = configurationName

    def appliesTo(name: String): Boolean = configurationName == name

    def apply(project: Project): Unit = if requirements.length > 0 then
      val configuration: Configuration = Configurations.configuration(project, configurationName)
      requirements.map(_.apply(
        project = project,
        scalaLibrary = scalaLibrary,
        configuration = configuration
      ))

    def missing(project: Project): Seq[org.gradle.api.artifacts.Dependency] =
      val declared: Seq[org.gradle.api.artifacts.Dependency] = Configurations
        .declaredDependencies(Configurations.configuration(project, configurationName))
      requirements.toSeq
        .filterNot(requirement => declared.exists(requirement.declaredAs))
        .map(requirement => project.getDependencies.create(requirement.notation(scalaLibrary)))
