package org.podval.tools.build

import org.gradle.api.Project
import org.gradle.api.artifacts.Configuration
import org.podval.tools.util.{Classpath, Configurations, Files}
import scala.jdk.CollectionConverters.IterableHasAsScala
import java.io.File

sealed trait ScalaLibrary:
  def scalaVersion: ScalaVersion.Known

  final def scalaBinaryVersionPrefix: Version = scalaVersion.binaryVersion.prefix

  def scala2BinaryVersionPrefix: Version

  def scalaVersion(
    isPublishedForScala3: Boolean,
    isPublishedForScala2: Boolean
  ): Option[ScalaVersion]

  final def verifyClasspath(source: String, classPath: Iterable[File]): Unit =
    ScalaLibrary.verifyClasspath(
      expectedScalaVersion = scalaVersion.toString,
      expectedScala2BinaryVersion = scala2BinaryVersionPrefix.toString,
      source = source,
      classPath = classPath
    )

object ScalaLibrary:
  def verifyClasspath(
    expectedScalaVersion: String,
    expectedScala2BinaryVersion: String,
    source: String,
    classPath: Iterable[File]
  ): Unit =
    val other: ScalaLibrary = ScalaLibrary.fromClasspath(
      source = source,
      classPath = classPath
    )
    // Scala 3.7 publishes against scala-library 2.13, and resolution may select a newer 2.13 patch
    // than the one recorded while resolving scala3-library. The Scala version and the Scala 2 binary
    // line are what dependency coordinates use.
    require(
      (expectedScalaVersion == other.scalaVersion.toString) &&
      (expectedScala2BinaryVersion == other.scala2BinaryVersionPrefix.toString),
      s"Scala library changed from ($expectedScalaVersion, Scala 2 $expectedScala2BinaryVersion) to $other"
    )
  private sealed trait Scala3 extends ScalaLibrary:
    def scala2Version: ScalaVersion

    final override def scala2BinaryVersionPrefix: Version = scala2Version.binaryVersion.prefix

    final override def scalaVersion(
      isPublishedForScala3: Boolean,
      isPublishedForScala2: Boolean
    ): Option[ScalaVersion] =
      Option.when(isPublishedForScala3)(scalaVersion)
        .orElse(Option.when(isPublishedForScala2)(scala2Version))

  private final class Scala3WithScala3Library(
    override val scalaVersion: ScalaVersion.Known
  ) extends Scala3:
    require(scalaVersion.binaryVersion == ScalaBinaryVersion.Scala3WithScala3Library)
    require(scala2Version.binaryVersion == ScalaBinaryVersion.Scala2_13)

    override def toString: String = s"Scala3WithScala3Library($scalaVersion)"
    override def scala2Version: ScalaVersion = ScalaVersion.Unknown2_13

  private final class Scala3WithScala2Library(
    override val scalaVersion: ScalaVersion.Known,
    override val scala2Version: ScalaVersion
  ) extends Scala3:
    require(scalaVersion.binaryVersion == ScalaBinaryVersion.Scala3WithScala2Library)
    require(scala2Version.binaryVersion.isInstanceOf[ScalaBinaryVersion.Scala2])

    override def toString: String = s"Scala3WithScala2Library($scalaVersion, $scala2Version)"

  private final class Scala2(
    override val scalaVersion: ScalaVersion.Known
  ) extends ScalaLibrary:
    require(scalaVersion.binaryVersion.isInstanceOf[ScalaBinaryVersion.Scala2])

    override def toString: String = s"Scala2($scalaVersion)"
    override def scala2BinaryVersionPrefix: Version = scalaBinaryVersionPrefix

    override def scalaVersion(
      isPublishedForScala3: Boolean,
      isPublishedForScala2: Boolean
    ): Option[ScalaVersion] = Option.when(isPublishedForScala2)(scalaVersion)

  def fromScalaVersion(scala: ScalaVersion.Known): ScalaLibrary = scala match
    case scala3@ScalaVersion.Known(ScalaBinaryVersion.Scala3WithScala3Library, _) =>
      Scala3WithScala3Library(scala3)
    case scala3@ScalaVersion.Known(ScalaBinaryVersion.Scala3WithScala2Library, _) =>
      Scala3WithScala2Library(scala3, ScalaVersion.Unknown2_13)
    case scala2@ScalaVersion.Known(_: ScalaBinaryVersion.Scala2, _) =>
      Scala2(scala2)
  
  def fromImplementationConfiguration(project: Project): ScalaLibrary =
    val implementation: Configuration = Configurations.implementation(project)
    ScalaLibrary(
      project = Some(project),
      source = s"in configuration '${implementation.getName}'",
      isFromClasspath = false,
      find = _.findAllInConfiguration(implementation)
    )

  def fromAmbientClasspath(project: Project): ScalaLibrary = fromClasspath(
    source = "ambient classpath",
    classPath = Classpath
      .get
      .filter(_.getProtocol == "file")
      .map(Files.url2file)
  )
  
  private def fromClasspath(
    source: String,
    classPath: Iterable[File]
  ): ScalaLibrary = ScalaLibrary(
    project = None,
    source = s"on $source: ${classPath.mkString(", ")}",
    isFromClasspath = true,
    find = _.findAllInClasspath(classPath)
  )

  private def apply(
    project: Option[Project],
    source: String,
    isFromClasspath: Boolean,
    find: JavaDependency => Seq[DependencyVersion]
  ): ScalaLibrary =
    def toScalaVersion(withVersion: DependencyVersion): ScalaVersion.Known =
      ScalaVersion(withVersion.version.nonCompound)

    // Note: version does not affect find(); for example find(Scala2_13)
    // finds any Scala 2 library, even if it is 2.12, not 2.13 - and even if it is 3.8.0 :)
    // Two declared versions on a configuration are ambiguous.
    // The plugin ambient classpath can contain both scala-library 3 and scala-library 2.13,
    // so a classpath lookup still takes the first match.
    def one(dependency: JavaDependency): Option[DependencyVersion] =
      val found: Seq[DependencyVersion] = find(dependency)
      if isFromClasspath then found.headOption
      else
        val versions: Seq[String] = found.map(_.version.toString).distinct.sorted
        versions match
          case Seq() => None
          case Seq(_) => found.headOption
          case _ => throw IllegalArgumentException(
            s"Multiple ${dependency.artifact} versions $source: ${versions.mkString(", ")}."
          )

    (
      one(ScalaBinaryVersion.Scala3WithScala3Library),
      one(ScalaBinaryVersion.Scala2_13)
    ) match

      case (None, None) =>
        throw IllegalArgumentException(s"No Scala library $source.")

      case (None, Some(scala2)) =>
        Scala2(toScalaVersion(scala2))

      case (Some(scala3), Some(scala2)) =>
        require(isFromClasspath, s"Both Scala 3 and Scala 2 library present $source.")

        val scala2Version: ScalaVersion.Known = toScalaVersion(scala2)
        toScalaVersion(scala3) match
          case scala3@ScalaVersion.Known(ScalaBinaryVersion.Scala3WithScala3Library, _) =>
            require(scala2Version == scala3)
            Scala3WithScala3Library(scala3)
          case scala3@ScalaVersion.Known(ScalaBinaryVersion.Scala3WithScala2Library, _) =>
            Scala3WithScala2Library(scala3, scala2Version)
          case scala2@ScalaVersion.Known(_: ScalaBinaryVersion.Scala2, _) =>
            throw IllegalArgumentException(s"$scala2 is not a Scala 3 version")

      case (Some(scala3), None) =>
        require(!isFromClasspath, s"No Scala 2 library $source.")
        toScalaVersion(scala3) match
          case known @ ScalaVersion.Known(ScalaBinaryVersion.Scala3WithScala3Library, _) =>
            // Scala 3.8+ ships its own scala-library and fixes scala2Version to Unknown2_13,
            // so no configuration-time resolution is needed.
            Scala3WithScala3Library(known)
          case _ =>
            // When constructing Scala 3.0–3.7 ScalaLibrary `fromImplementationConfiguration`,
            // we do not get Scala 2 library dependency - and we need it for dependencies with `isScalaVersionFull`;
            // we can't resolve the `runtimeClasspath` configuration,
            // because we need to add dependencies to various configurations,
            // some of which feed into `runtimeClasspath`;
            // so we transitively resolve the Scala 3 library dependency
            // and build ScalaLibrary from the resulting classpath:
            val resolvedProject: Project = project.get
            val classPath: Iterable[File] = scala3.resolve(
              resolvedProject,
              transitive = true,
              resolve = (configuration: Configuration) => configuration.asScala
            )
            resolvedProject.getLogger.info("Resolved {}: {}", Array[AnyRef](scala3, classPath)*)
            fromClasspath(
              source = s"'$scala3' resolved",
              classPath = classPath
            )
