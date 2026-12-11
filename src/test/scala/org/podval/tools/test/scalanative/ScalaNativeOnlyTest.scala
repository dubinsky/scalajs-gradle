package org.podval.tools.test.scalanative

import org.podval.tools.build.{Backend, ScalaBinaryVersion, ScalaVersion}
import org.podval.tools.scalanative.ScalaNativeBackend
import org.podval.tools.test.testproject.{Feature, Fixture, ForClass, GroupingFunSpec}

// A build whose only backend is Scala Native must link and run without Scala.js on the plugin's classpath.
// The mixed-backend projects in FrameworksTest do not catch a Scala Native class that references Scala.js:
// there, the Scala.js linker is on the plugin's classpath too.
//
// The plugin adds backend jars to its own class loader, and a Gradle daemon reuses that class loader
// across builds. If this project ran in a daemon that had built a Scala.js project before,
// the Scala.js linker would already be on the plugin's classpath and this test would not catch anything.
// Daemon JVM arguments that no other test project uses give this project a daemon of its own.
class ScalaNativeOnlyTest extends GroupingFunSpec:
  groupTestByFixtureAndCombined()

  override protected def features: Seq[Feature] = Seq(Feature("Scala Native only"))
  override protected def fixtures: Seq[Fixture] = Seq(ScalaNativeOnlyFixture)
  override protected def backends: Set[Backend] = Set(ScalaNativeBackend)
  override protected def scalaVersions: Seq[ScalaVersion.Known] = Seq(ScalaBinaryVersion.Scala3WithScala3Library.scalaVersionDefault)
  override protected def checkRun: Boolean = true

  override protected def daemonJvmArguments: Seq[String] = Seq("-Dorg.podval.tools.test.daemon=scala-native-only")

  override protected def buildGradleFragments: Seq[String] = Seq(
    s"""link {
       |  mainClass = '${ForClass.testPackage}.${ScalaNativeOnlyFixture.mainSources.head.name}'
       |}
       |""".stripMargin
  )
