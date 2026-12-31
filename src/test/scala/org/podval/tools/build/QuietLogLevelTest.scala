package org.podval.tools.build

import org.podval.tools.test.testproject.{Fragments, TestProject}
import org.podval.tools.util.Files
import org.scalatest.flatspec.AnyFlatSpec
import org.scalatest.matchers.should.Matchers
import java.io.File

class QuietLogLevelTest extends AnyFlatSpec, Matchers:
  "a warning from a test" should "be hidden by --quiet" in:
    val project: TestProject = write()
    val normal: String = project.build("test", "-i")
    normal should include("quiet-warn-marker")
    val quiet: String = project.build("test", "--quiet")
    quiet should not include "quiet-warn-marker"

  private def write(): TestProject =
    val testProject: TestProject = TestProject(Seq("quiet-log-level"))
    val writer = testProject.writer(None)
    writer.writeSettings(Seq(
      Fragments.settingsManagement,
      Fragments.rootProjectName("quiet-log-level"),
      Fragments.includeScalaJsPluginBuild
    ))
    writer.writeProperties(Seq(Backend.property -> "jvm"))
    writer.writeBuild(Seq(
      Fragments.applyScalaJsPlugin,
      "scala.scalaVersion = '3.10.1'",
      """dependencies {
        |  testImplementation scalaBackend.testFramework(org.podval.tools.test.framework.MUnit)
        |}
        |""".stripMargin
    ))
    Files.write(
      File(testProject.projectDir, "src/test/scala/example/WarnTest.scala"),
      // junit-interface logs an ignored test through Logger.warn.
      // ScalaTest alert is logged at INFO, which --quiet would hide even if
      // the plugin treated --quiet as the default lifecycle level.
      """package example
        |final class WarnTest extends munit.FunSuite {
        |  test("quiet-warn-marker".ignore) {}
        |}
        |""".stripMargin
    )
    testProject
