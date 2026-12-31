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
        |  testImplementation scalaBackend.testFramework(org.podval.tools.test.framework.ScalaTest)
        |}
        |""".stripMargin
    ))
    Files.write(
      File(testProject.projectDir, "src/test/scala/example/WarnTest.scala"),
      """package example
        |import org.scalatest.funsuite.AnyFunSuite
        |final class WarnTest extends AnyFunSuite {
        |  test("warn") {
        |    alert("quiet-warn-marker")
        |  }
        |}
        |""".stripMargin
    )
    testProject
