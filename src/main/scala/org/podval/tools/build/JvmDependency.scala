package org.podval.tools.build

import org.gradle.api.artifacts.Configuration
import scala.jdk.CollectionConverters.SetHasAsScala
import java.io.File

trait JvmDependency extends Dependency:
  def forBackend(backend: Option[Backend]): JvmDependency

  def backend: Backend

  def isVersionCompound: Boolean

  def isScalaVersion(scalaVersion: Option[Version]): Boolean
  
  def fromVersion(scalaVersion: Option[Version], version: Version.Pre): DependencyVersion

  def withVersion(scalaLibrary: ScalaLibrary, version: Version): DependencyVersion

  final override def classifier: Option[String] = None

  final override def extension: Option[String] = None

  final override def backendSuffix: Option[String] = backend.artifactSuffix

  final def require(version: Version = versionDefault): DependencyRequirement = DependencyRequirement(
    dependency = this,
    version = version
  )

  final def findInConfiguration(configuration: Configuration): Option[DependencyVersion] =
    findAllInConfiguration(configuration).headOption

  final def findAllInConfiguration(configuration: Configuration): Seq[DependencyVersion] = configuration
    .getAllDependencies
    .asScala
    .toSeq
    .map(Artifact.fromDependency)
    .flatMap(find)

  final def findInDeclared(configuration: Configuration): Option[DependencyVersion] =
    org.podval.tools.util.Configurations
      .declaredDependencies(configuration)
      .map(Artifact.fromDependency)
      .flatMap(find)
      .headOption

  final def findInClasspath(classpath: Iterable[File]): Option[DependencyVersion] =
    findAllInClasspath(classpath).headOption

  final def findAllInClasspath(classpath: Iterable[File]): Seq[DependencyVersion] = classpath
    .toSeq
    .map(Artifact.fromFile)
    .flatMap(find)

  private def find(artifact: Artifact): Option[DependencyVersion] =
    val scalaVersion: Option[Version] = artifact.scalaVersion.map(Version(_))
    val extension: Option[String] = this.extension
    // Match the artifact before parsing the version. A compound lookup parses the
    // text before '+' as a Scala version, and an unrelated dependency such as
    // 0.1.0+12-abcdef must not fail that parse.
    val found: Boolean =
      isScalaVersion(scalaVersion) &&
      artifact.group.fold(true)(_ == group) &&
      (artifact.name == this.artifact) &&
      (artifact.backend == backend.artifactSuffix) &&
      (artifact.classifier == classifier) &&
      ((artifact.extension == extension) || (extension.isEmpty && artifact.extension.contains("jar")))

    if !found then None
    else artifact.version.flatMap(Version.parse(isVersionCompound, _)).map: (version: Version.Pre) =>
      fromVersion(scalaVersion = scalaVersion, version = version)
