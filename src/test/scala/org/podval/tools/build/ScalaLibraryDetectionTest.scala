package org.podval.tools.build

import org.podval.tools.jvm.JvmBackend
import org.podval.tools.test.testproject.{Fragments, TestProject}
import org.scalatest.flatspec.AnyFlatSpec
import org.scalatest.matchers.should.Matchers

// Two scala-library versions on implementation used to depend on Set iteration order.
class ScalaLibraryDetectionTest extends AnyFlatSpec, Matchers:
  private val scala213: ScalaVersion.Known = ScalaBinaryVersion.Scala2_13.scalaVersionDefault
  private val scala212: ScalaVersion.Known = ScalaBinaryVersion.Scala2_12.scalaVersionDefault

  "one scala-library version" should "detect Scala 2.13" in:
    project("one-version", extraLibrary = None).build("help") should include("BUILD SUCCESSFUL")

  "the same scala-library version twice" should "still detect Scala 2.13" in:
    project("same-version", extraLibrary = Some(scala213)).build("help") should include("BUILD SUCCESSFUL")

  "two scala-library versions" should "fail and name both versions" in:
    val output: String = project("two-versions", extraLibrary = Some(scala212)).buildAndFail("help")
    output should include("Multiple scala-library versions")
    output should include(scala212.version.toString)
    output should include(scala213.version.toString)

  "two scala-library versions after testFramework" should "fail and name both versions" in:
    val output: String = project(
      "two-versions-after-test-framework",
      extraLibrary = Some(scala212),
      detectBeforeExtraLibrary = true
    ).buildAndFail("help")
    output should include("Multiple scala-library versions")
    output should include(scala212.version.toString)
    output should include(scala213.version.toString)

  private def project(
    caseName: String,
    extraLibrary: Option[ScalaVersion.Known],
    detectBeforeExtraLibrary: Boolean = false
  ): TestProject =
    val testProject: TestProject = TestProject(Seq("scala-library-detection", caseName))
    val writer = testProject.writer(None)
    writer.writeSettings(Seq(
      Fragments.settingsManagement,
      Fragments.rootProjectName(s"scala-library-$caseName"),
      Fragments.includeScalaJsPluginBuild
    ))
    writer.writeProperties(Seq(Backend.property -> JvmBackend.name))
    val extra: String = extraLibrary.fold("")(version =>
      s"implementation 'org.scala-lang:scala-library:$version'"
    )
    // testFramework reads the Scala library while dependencies {} is still running.
    val detect: String =
      if detectBeforeExtraLibrary then
        "testImplementation scalaBackend.testFramework(org.podval.tools.test.framework.MUnit)"
      else ""
    writer.writeBuild(Seq(
      """plugins {
        |  id 'org.podval.tools.scala' version '0.0.0'
        |}
        |""".stripMargin,
      Fragments.scalaVersion(scala213),
      s"""dependencies {
         |  $detect
         |  $extra
         |}
         |""".stripMargin
    ))
    testProject
