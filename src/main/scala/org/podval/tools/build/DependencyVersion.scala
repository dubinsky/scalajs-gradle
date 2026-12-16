package org.podval.tools.build

import org.gradle.api.Project
import org.gradle.api.artifacts.Configuration
import org.gradle.api.artifacts.repositories.{IvyArtifactRepository, IvyPatternRepositoryLayout}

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
  // The Node repository is added for this resolution and removed before the method returns.
  def resolve[R](
    project: Project,
    transitive: Boolean,
    resolve: Configuration => R
  ): R = dependency.repository match
    case None => resolveDetached(project, transitive, resolve)
    case Some(spec) =>
      // A repository left on the project hides repositories declared in settings.
      // Add the Node repository only for this resolution, then remove it.
      // Do not clear the repositories that were already there.
      val ivyRepository: IvyArtifactRepository = project.getRepositories.ivy((ivy: IvyArtifactRepository) =>
        ivy.setName("org.podval.tools.nodejs")
        ivy.setUrl(spec.url)
        ivy.patternLayout((layout: IvyPatternRepositoryLayout) =>
          layout.artifact(spec.artifactPattern)
          layout.ivy(spec.ivy)
        )
        // Gradle 6.0 broke Node.js retrieval;
        // from https://github.com/gradle/gradle/issues/11006 and code referenced there
        // https://github.com/gradle/gradle/blob/b189979845c591d8c4a0032527383df0f6d679b2/subprojects/javascript/src/main/java/org/gradle/plugins/javascript/base/JavaScriptRepositoriesExtension.java#L53
        // it seems that to re-gain Gradle 5.6 behaviour, this needs to be done:
        // Indicates that this repository may not contain metadata files...
        ivy.metadataSources((sources: IvyArtifactRepository.MetadataSources) => sources.artifact())
      )
      try resolveDetached(project, transitive, resolve)
      finally
        val removed: Boolean = project.getRepositories.remove(ivyRepository)
        if !removed then project.getLogger.warn(s"Did not remove Node repository after resolving $this")

  private def resolveDetached[R](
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

