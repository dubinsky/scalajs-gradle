package org.podval.tools.scalajs

import org.podval.tools.build.{Backend, ScalaBinaryVersion}
import org.podval.tools.test.testproject.{Fragments, TestProject}
import org.podval.tools.util.Files
import org.scalatest.flatspec.AnyFlatSpec
import org.scalatest.matchers.should.Matchers
import java.io.File

class RunLinkWiringTest extends AnyFlatSpec, Matchers:
  private val scala3 = ScalaBinaryVersion.Scala3WithScala3Library.scalaVersionDefault

  "Scala.js run" should "follow link moduleKind when run is configured first" in:
    val project = write("run-then-link", Seq(runThenLink, runReport), mainSource = true)
    val output = project.build("report")
    output should cacheStored
    output should include("RUN_LINKED_MODULE_KIND ESModule")
    output should include("LINK_MODULE_KIND ESModule")
    val ran = project.build("run")
    ran should cacheStored
    ran should include("run-link-wiring")
    val reused = project.build("run")
    reused should include("Reusing configuration cache")
    reused should include("run-link-wiring")

  it should "follow link moduleKind when link is configured first" in:
    val project = write("link-then-run", Seq(linkThenRun, runReport))
    val output = project.build("report")
    output should cacheStored
    output should include("RUN_LINKED_MODULE_KIND ESModule")
    output should include("LINK_MODULE_KIND ESModule")

  it should "follow link moduleKind set in afterEvaluate" in:
    val project = write("run-then-after-evaluate", Seq(runThenAfterEvaluate, runReport))
    val output = project.build("report")
    output should cacheStored
    output should include("RUN_LINKED_MODULE_KIND ESModule")
    output should include("LINK_MODULE_KIND ESModule")

  it should "follow link useWebAssembly when run is configured first" in:
    val project = write("run-then-wasm", Seq(runThenWasm, runReport))
    val output = project.build("report")
    output should cacheStored
    output should include("RUN_LINKED_WASM true")
    output should include("LINK_WASM true")
    output should include("RUN_LINKED_MODULE_KIND ESModule")
    output should include("LINK_MODULE_KIND ESModule")

  "Scala.js test" should "follow linkTest moduleKind when test is configured first" in:
    val project = write("test-then-link", Seq(testThenLink, testReport))
    val output = project.build("report")
    output should cacheStored
    output should include("TEST_LINKED_MODULE_KIND ESModule")
    output should include("LINK_TEST_MODULE_KIND ESModule")

  it should "follow linkTest moduleKind when linkTest is configured first" in:
    val project = write("link-then-test", Seq(linkThenTest, testReport))
    val output = project.build("report")
    output should cacheStored
    output should include("TEST_LINKED_MODULE_KIND ESModule")
    output should include("LINK_TEST_MODULE_KIND ESModule")

  it should "follow linkTest useWebAssembly when test is configured first" in:
    val project = write("test-then-wasm", Seq(testThenWasm, testReport))
    val output = project.build("report")
    output should cacheStored
    output should include("TEST_LINKED_WASM true")
    output should include("LINK_TEST_WASM true")
    output should include("TEST_LINKED_MODULE_KIND ESModule")
    output should include("LINK_TEST_MODULE_KIND ESModule")

  it should "clamp maxParallelForks to 1 on manually registered ScalaJSRunTask.Test" in:
    val customTest =
      """tasks.register('extraTest', org.podval.tools.scalajs.ScalaJSRunTask.Test) {
        |  linkTask = tasks.named('linkTest')
        |  maxParallelForks = 4
        |}
        |tasks.register('report')
        |gradle.projectsEvaluated {
        |  def extra = tasks.named('extraTest').get()
        |  def forks = extra.maxParallelForks
        |  def nonForking = extra.testsCanNotBeForked.get()
        |  tasks.named('report').configure {
        |    def captured = "EXTRA_MAX_FORKS $forks\nEXTRA_NON_FORKING $nonForking"
        |    doLast { println(captured) }
        |  }
        |}
        |""".stripMargin
    val project = write("custom-test-forks", Seq(customTest))
    val output = project.build("report")
    output should cacheStored
    output should include("EXTRA_MAX_FORKS 1")
    output should include("EXTRA_NON_FORKING true")

  private def cacheStored =
    include("Configuration cache entry stored") or include("Reusing configuration cache")

  private def write(caseName: String, fragments: Seq[String], mainSource: Boolean = false): TestProject =
    val testProject: TestProject = TestProject(Seq("run-link-wiring", caseName))
    val writer = testProject.writer(None)
    writer.writeSettings(Seq(
      Fragments.settingsManagement,
      Fragments.rootProjectName(caseName),
      Fragments.includeScalaJsPluginBuild
    ))
    writer.writeProperties(Seq(Backend.property -> "js"))
    writer.writeBuild(Seq(
      Fragments.applyScalaJsPlugin,
      Fragments.scalaVersion(scala3)
    ) ++ fragments)
    if mainSource then
      Files.write(
        File(testProject.projectDir, "src/main/scala/example/Main.scala"),
        """package example
          |object Main:
          |  def main(args: Array[String]): Unit =
          |    println("run-link-wiring")
          |""".stripMargin
      )
    testProject

  private def runThenLink: String =
    """run {
      |}
      |link {
      |  moduleKind = 'ESModule'
      |  moduleInitializers {
      |    main {
      |      className = 'example.Main'
      |      mainMethodName = 'main'
      |      mainMethodHasArgs = true
      |    }
      |  }
      |}
      |""".stripMargin

  private def linkThenRun: String =
    """link {
      |  moduleKind = 'ESModule'
      |}
      |run {
      |}
      |""".stripMargin

  private def runThenAfterEvaluate: String =
    """run {
      |}
      |afterEvaluate {
      |  link {
      |    moduleKind = 'ESModule'
      |  }
      |}
      |""".stripMargin

  private def runThenWasm: String =
    """run {
      |}
      |link {
      |  moduleKind = 'ESModule'
      |  useWebAssembly = true
      |  esVersion = '2022'
      |}
      |""".stripMargin

  private def testThenLink: String =
    """test {
      |}
      |tasks.named('linkTest') {
      |  moduleKind = 'ESModule'
      |}
      |""".stripMargin

  private def linkThenTest: String =
    """tasks.named('linkTest') {
      |  moduleKind = 'ESModule'
      |}
      |test {
      |}
      |""".stripMargin

  private def testThenWasm: String =
    """test {
      |}
      |tasks.named('linkTest') {
      |  moduleKind = 'ESModule'
      |  useWebAssembly = true
      |  esVersion = '2022'
      |}
      |""".stripMargin

  // Capture after the build script, including afterEvaluate, has finished.
  private def runReport: String =
    """tasks.register('report')
      |gradle.projectsEvaluated {
      |  def runner = tasks.named('run').get()
      |  def linked = tasks.named('link').get()
      |  def text = [
      |    'RUN_LINKED_MODULE_KIND ' + runner.linkedModuleKind.get(),
      |    'LINK_MODULE_KIND ' + linked.moduleKind.get(),
      |    'RUN_LINKED_WASM ' + runner.linkedUseWebAssembly.get(),
      |    'LINK_WASM ' + linked.useWebAssembly.get()
      |  ].join('\n').toString()
      |  tasks.named('report').configure {
      |    def captured = text
      |    doLast { println(captured) }
      |  }
      |}
      |""".stripMargin

  private def testReport: String =
    """tasks.register('report')
      |gradle.projectsEvaluated {
      |  def tester = tasks.named('test').get()
      |  def linked = tasks.named('linkTest').get()
      |  def text = [
      |    'TEST_LINKED_MODULE_KIND ' + tester.linkedModuleKind.get(),
      |    'LINK_TEST_MODULE_KIND ' + linked.moduleKind.get(),
      |    'TEST_LINKED_WASM ' + tester.linkedUseWebAssembly.get(),
      |    'LINK_TEST_WASM ' + linked.useWebAssembly.get()
      |  ].join('\n').toString()
      |  tasks.named('report').configure {
      |    def captured = text
      |    doLast { println(captured) }
      |  }
      |}
      |""".stripMargin
