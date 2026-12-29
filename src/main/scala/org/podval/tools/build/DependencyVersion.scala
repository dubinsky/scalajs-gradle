package org.podval.tools.build

import org.gradle.api.Project
import org.gradle.api.artifacts.Configuration

final class DependencyVersion(
  val dependency: Dependency,
  val version: Version.Pre,
  val scalaVersion: Option[Version]
):
  override def toString: String = dependencyNotation

  def dependencyNotation: String = artifact.dependencyNotation

  def fileName: String = artifact.fileName

  private def artifact: Artifact = Artifact(
    group = Some(dependency.group),
    name = dependency.artifact,
    backend = dependency.backendSuffix,
    scalaVersion = scalaVersion.map(_.toString),
    version = Some(version.toString),
    classifier = dependency.classifier,
    extension = dependency.extension
  )

  // Callers run during configuration. The configuration cache rejects Project at execution.
  def resolve[R](
    project: Project,
    transitive: Boolean,
    resolve: Configuration => R
  ): R =
    project.getLogger.info(s"Resolving $this", null, null, null)
    val configuration: Configuration = project.getConfigurations.detachedConfiguration(
      project.getDependencies.create(dependencyNotation)
    )
    configuration.setDescription(s"Detached Configuration for resolving $this")
    configuration.setTransitive(transitive)
    resolve(configuration)

