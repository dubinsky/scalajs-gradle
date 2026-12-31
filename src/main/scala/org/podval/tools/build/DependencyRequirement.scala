package org.podval.tools.build

import org.gradle.api.artifacts.Configuration
import org.gradle.api.{GradleException, Project}
import org.podval.tools.util.Configurations
import scala.jdk.CollectionConverters.CollectionHasAsScala

final class DependencyRequirement(
  dependency: JvmDependency,
  version: Version
):
  def notation(scalaLibrary: ScalaLibrary): String = dependency
    .withVersion(scalaLibrary = scalaLibrary, version = version)
    .dependencyNotation

  def declaredAs(declared: String): Boolean =
    declared == dependency.artifact || declared.startsWith(s"${dependency.artifact}_")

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

    // First pass must not read the configuration being filled.
    def missing(
      project: Project,
      scalaLibrary: ScalaLibrary,
      already: Set[String]
    ): Seq[org.gradle.api.artifacts.Dependency] =
      val declared: Set[String] = already ++ declaredModules(project, configurationName)
      requirements.toSeq
        .filterNot(requirement => declared.exists(requirement.declaredAs))
        .map(requirement => project.getDependencies.create(requirement.notation(scalaLibrary)))

    private def declaredModules(project: Project, filling: String): Set[String] =
      Option(project.getConfigurations.findByName("api"))
        .filter(_ => filling == "implementation")
        .toSeq
        .flatMap(_.getAllDependencies.asScala)
        .map(_.getName)
        .toSet
