package org.podval.tools.test.framework

import org.podval.tools.build.Backend
import org.podval.tools.test.testproject.{Fragments, TestProject}
import org.podval.tools.util.Files
import org.scalatest.flatspec.AnyFlatSpec
import org.scalatest.matchers.should.Matchers
import java.io.File

class ReportDirectoryTest extends AnyFlatSpec, Matchers:
  "Specs2 and ZIO Test" should "write reports under a custom build directory" in:
    val testProject: TestProject = TestProject(Seq("report-directory"))
    val writer = testProject.writer(None)
    writer.writeSettings(Seq(
      Fragments.settingsManagement,
      Fragments.rootProjectName("report-directory"),
      Fragments.includeScalaJsPluginBuild
    ))
    writer.writeProperties(Seq(Backend.property -> "jvm"))
    writer.writeBuild(Seq(
      Fragments.applyScalaJsPlugin,
      "scala.scalaVersion = '3.10.1'",
      "layout.buildDirectory.set(layout.projectDirectory.dir('custom-build'))",
      """dependencies {
        |  testImplementation scalaBackend.testFramework(org.podval.tools.test.framework.Specs2)
        |  testImplementation scalaBackend.testFramework(org.podval.tools.test.framework.ZioTest)
        |}
        |""".stripMargin
    ))
    Files.write(
      File(testProject.projectDir, "src/test/scala/example/Specs2ReportTest.scala"),
      """package example
        |import org.specs2.mutable.Specification
        |final class Specs2ReportTest extends Specification {
        |  "report" in { success }
        |}
        |""".stripMargin
    )
    Files.write(
      File(testProject.projectDir, "src/test/scala/example/ZioReportTest.scala"),
      """package example
        |import zio.test._
        |object ZioReportTest extends ZIOSpecDefault {
        |  override def spec = test("report") { assertTrue(true) }
        |}
        |""".stripMargin
    )

    val output: String = testProject.build("test", "-i")
    output should include("BUILD SUCCESSFUL")
    output should include("[ZioTest]")
    File(testProject.projectDir, "custom-build/reports/tests/test-reports-zio/output.json").isFile shouldBe true
    File(testProject.projectDir, "build/reports/tests/test-reports-zio/output.json").isFile shouldBe false
    val specs2Stats: File = File(testProject.projectDir, "custom-build/reports/tests/specs2-reports/stats")
    (specs2Stats.isDirectory || specs2Stats.isFile) shouldBe true
    File(testProject.projectDir, "build/reports/tests/specs2-reports/stats").exists() shouldBe false
