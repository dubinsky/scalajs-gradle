package org.podval.tools.build

import org.gradle.api.Project
import org.gradle.api.artifacts.Dependency as GDependency
import org.gradle.api.plugins.BasePluginExtension
import org.gradle.api.publish.PublishingExtension
import org.gradle.api.publish.maven.MavenPublication
import org.podval.tools.util.Extensions
import org.podval.tools.util.Strings.{prefix, split}
import scala.util.matching.Regex
import scala.collection.mutable.ListBuffer
import java.io.File

final class Artifact(
  val group: Option[String],
  val name: String,
  val backend: Option[String],
  val scalaVersion: Option[String],
  val version: Option[String],
  val classifier: Option[String],
  val extension: Option[String]
):
  override def toString: String = dependencyNotation

  def fileName: String =
    nameToString +
    "-" +
    versionString +
    prefix("-", classifier) +
    "." +
    extension.getOrElse("jar")

  def dependencyNotation: String =
    groupString +
    ":" +
    nameToString +
    ":" +
    versionString +
    prefix(":", classifier) +
    prefix("@", extension)

  private def versionString: String = version.getOrElse(
    throw IllegalArgumentException(s"No version for artifact '$name'.")
  )

  private def groupString: String = group.getOrElse(
    throw IllegalArgumentException(s"No group for artifact '$name'.")
  )

  private def nameToString: String =
    name +
    prefix("_", backend) +
    prefix("_", scalaVersion)

object Artifact:
  // Name, then a hyphen, then a dotted version. A hyphenated prerelease
  // (3.8.0-RC1, 2.13.0-M3, 3.8.0-SNAPSHOT) stays part of the version.
  // The last dot is the extension. A name that does not match, such as
  // scala-library-2.13.18-sources.jar, still splits on the last hyphen.
  private val VersionedFileName: Regex =
    """^(.*)-(\d+(?:\.\d+)+(?:-(?:RC|M|SNAPSHOT)[0-9A-Za-z.]*)?)\.([^.]+)$""".r

  def suffix(
    backend: Backend,
    scalaLibrary: ScalaLibrary
  ): String =
    s"${prefix("_", backend.artifactSuffix)}_${scalaLibrary.scalaVersion.crossVersion}"

  def configureMavenPublications(
    project: Project,
    projectName: String,
    artifactSuffix: String
  ): Unit =
    if artifactSuffix.isEmpty then
      project.getLogger.info("Artifact suffix is disabled.", Array.empty[AnyRef]*)
    project.getPluginManager.withPlugin(
      "maven-publish",
      _ =>
        // base.archivesName defaults to the project name. Read it at projectsEvaluated,
        // after the build script and afterEvaluate have assigned it.
        val archivesName: String = Extensions
          .getByType(project, classOf[BasePluginExtension])
          .getArchivesName
          .get
        val published: String = archivesName + artifactSuffix
        val publishing: PublishingExtension =
          Extensions.getByType(project, classOf[PublishingExtension])
        val suffixedPublicationNames: ListBuffer[String] = ListBuffer.empty

        publishing.getPublications.withType(classOf[MavenPublication]).configureEach: (publication: MavenPublication) =>
          val current: String = publication.getArtifactId
          if (current == projectName || current == archivesName) && !current.endsWith(".gradle.plugin") then
            publication.setArtifactId(published)
            val publicationName: String = publication.getName
            // The marker id is assigned after create, so a suffix here is temporary.
            if artifactSuffix.nonEmpty && !publicationName.endsWith("PluginMarkerMaven") then
              suffixedPublicationNames += publicationName

        // A later afterEvaluate callback can still overwrite the id.
        // configurePublishedCoordinates runs from projectsEvaluated, when that chance has passed.
        def logSuffix(): Unit =
          suffixedPublicationNames.foreach: (publicationName: String) =>
            val publication: MavenPublication = publishing
              .getPublications
              .withType(classOf[MavenPublication])
              .getByName(publicationName)
            if publication.getArtifactId == published then
              project.getLogger.info(
                "Publication '{}' uses artifact suffix '{}'.",
                Array[AnyRef](publicationName, artifactSuffix)*
              )

        if artifactSuffix.nonEmpty then
          if project.getState.getExecuted
          then logSuffix()
          else project.getGradle.projectsEvaluated(_ => logSuffix())
    )

  def fromFile(file: File): Artifact =
    val (name: String, version: Option[String], extension: Option[String]) = file.getName match
      case VersionedFileName(name, version, extension) => (name, Some(version), Some(extension))
      case _ =>
        val (nameAndVersion: String, extension: Option[String]) = split(file.getName, '.')
        val (name: String, version: Option[String]) = split(nameAndVersion, '-')
        (name, version, extension)
    from(
      group = None,
      nameString = name,
      version = version,
      classifier = None,
      extension = extension
    )

  def fromDependency(dependency: GDependency): Artifact =
    from(
      group = Option(dependency.getGroup),
      nameString = dependency.getName,
      version = Option(dependency.getVersion),
      classifier = None,
      extension = None
    )

  private def from(
    group: Option[String],
    nameString: String,
    version: Option[String],
    classifier: Option[String],
    extension: Option[String]
  ): Artifact =
    val (nameAndBackend: String, scalaVersion: Option[String]) = split(nameString, '_')
    val (name: String, backend: Option[String]) = split(nameAndBackend, '_')
    Artifact(
      group = group,
      name = name,
      backend = backend,
      scalaVersion = scalaVersion,
      version = version,
      classifier = classifier,
      extension = extension
    )
