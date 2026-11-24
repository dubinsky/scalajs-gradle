package org.podval.tools.backend

import org.podval.tools.build.{Backend, Dependency, ScalaBinaryVersion, TestFramework, Version}
import org.podval.tools.jvm.{JvmBackend, JUnit4Underlying}
import org.podval.tools.node.NodeInstaller
import org.podval.tools.scalajs.ScalaJSBackend
import org.podval.tools.scalanative.ScalaNativeBackend
import org.podval.tools.test.framework
import org.podval.tools.util.Files
import java.io.File

// Writes dependency versions into gradle.properties and the README attribute block.
// VersionsWriterTest fails when those files drift from this generator.
object VersionsWriter:
  val gradlePropertiesFile: File = File("gradle.properties")
  val readmeFile: File = File("README.adoc")
  val readmeBoundary: String = "// INCLUDED ATTRIBUTES"

  def main(args: Array[String]): Unit =
    Files.write(gradlePropertiesFile, gradlePropertiesLines)
    Files.splice(readmeFile, readmeBoundary, readmeAttributeLines)

  def gradlePropertiesLines: Seq[String] =
    Seq(
      "gitHubRepository=dubinsky/scalajs-gradle",
      s"${Backend.property} = ${JvmBackend.name}"
    ) ++
      versions.map((name, version) => s"version_${name.replace('-', '_')} = $version")

  def readmeAttributeLines: Seq[String] =
    attributes.map((name, value) => s":attribute-$name: $value") ++
      versions.map((name, version) => s":version-$name: $version")

  private val gradleVersion: Version = Version("9.9.2")
  private val pluginVersion: Version = Version("2.3.1")

  private def attributes: Seq[(String, String)] = Seq(
    "gradleVersionForBadge" -> gradleVersion.toString.replace("-", "--"),
    "pluginBackendProperty" -> Backend.property
  )

  private val versions: Seq[(String, Version)] =
    def testFrameworks: List[(String, Dependency)] = TestFramework
      .all
      .toList
      .map(framework =>
        val name: String = framework
          .name
          .toLowerCase
          .replace(" ", "-")
          .replace(".", "-")

        s"framework-$name" -> framework.dependency
      )

    Seq(
      "gradle"                  -> gradleVersion,
      "plugin"                  -> pluginVersion,
      "scalanative"             -> ScalaNativeBackend.versionDefault,
      "scalajs"                 -> ScalaJSBackend    .versionDefault,
      "framework-specs2-scala2" -> framework.Specs2.versionDefaultScala2,
      "framework-specs2-before-3-9" -> framework.Specs2.versionDefaultBeforeScala3_9
    ) ++
      (dependencies ++ testFrameworks).map((name, dependency) => name -> dependency.versionDefault)

  private def dependencies: Seq[(String, Dependency)] = Seq(
    "scala"                    -> ScalaBinaryVersion.Scala3WithScala3Library,
    "scala-213"                -> ScalaBinaryVersion.Scala2_13,
    "scala-212"                -> ScalaBinaryVersion.Scala2_12,

    "sbt-test-interface"       -> JvmBackend.SbtTestInterface,

    "scalajs-dom"              -> ScalaJSBackend.dom,
    "scalajs-env-jsdom-nodejs" -> ScalaJSBackend.jsDomNode,

    "node"                     -> NodeInstaller,

    "junit"                    -> JUnit4Underlying
  )
