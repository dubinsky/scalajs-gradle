package org.podval.tools.nonjvm

import org.podval.tools.build.{Backend, ScalaBinaryVersion}
import org.podval.tools.test.testproject.{Fragments, TestProject}
import org.podval.tools.util.Files
import org.scalatest.flatspec.AnyFlatSpec
import org.scalatest.matchers.should.Matchers
import java.io.File

class GradleHygieneTest extends AnyFlatSpec, Matchers:
  private val scala3 = ScalaBinaryVersion.Scala3WithScala3Library.scalaVersionDefault

  "Scala.js help" should "not resolve runtime, linker, or compiler-plugin configurations during evaluation" in:
    val project = write("js-lazy-help", "js", Seq(checkNoResolvedConfigurations))
    val output = project.build("help")
    output should include("RESOLVED_CONFIGURATIONS ")
    output.linesIterator.find(_.startsWith("RESOLVED_CONFIGURATIONS")).get.trim shouldBe "RESOLVED_CONFIGURATIONS"

  "Scala Native help" should "not resolve runtime, linker, or compiler-plugin configurations during evaluation" in:
    val project = write("native-lazy-help", "native", Seq(checkNoResolvedConfigurations))
    val output = project.build("help")
    output should include("RESOLVED_CONFIGURATIONS ")
    output.linesIterator.find(_.startsWith("RESOLVED_CONFIGURATIONS")).get.trim shouldBe "RESOLVED_CONFIGURATIONS"

  "ScalaCompiles" should "configure custom ScalaCompile tasks lazily" in:
    val customSourceSet =
      """sourceSets {
        |  integrationTest {}
        |}
        |tasks.register('report')
        |gradle.projectsEvaluated {
        |  def mainParams = tasks.named('compileScala').get().scalaCompileOptions.additionalParameters ?: []
        |  def customParams = tasks.named('compileIntegrationTestScala').get().scalaCompileOptions.additionalParameters ?: []
        |  def text = "MAIN_PARAMS ${mainParams.join(',')}\nCUSTOM_PARAMS ${customParams.join(',')}"
        |  tasks.named('report').configure {
        |    def captured = text
        |    doLast { println(captured) }
        |  }
        |}
        |""".stripMargin
    val project = write("js-custom-compile", "js", Seq(customSourceSet))
    val output = project.build("report")
    output should include("MAIN_PARAMS -java-output-version:17,-scalajs")
    output should include("CUSTOM_PARAMS -java-output-version:17,-scalajs")

  it should "keep scalaCompileOptions.additionalParameters mutable for downstream build scripts" in:
    val script =
      """tasks.withType(ScalaCompile).configureEach {
        |  scalaCompileOptions.additionalParameters.add('-deprecation')
        |}
        |tasks.register('report')
        |gradle.projectsEvaluated {
        |  def params = tasks.named('compileScala').get().scalaCompileOptions.additionalParameters.join(',')
        |  tasks.named('report').configure {
        |    def captured = "PARAMS $params"
        |    doLast { println(captured) }
        |  }
        |}
        |""".stripMargin
    val project = write("js-mutable-params", "js", Seq(script))
    val output = project.build("report")
    output should include("-scalajs")
    output should include("-deprecation")

  "Scala.js link" should "not let a second run task overwrite another run task's Node.js+DOM check" in:
    val script =
      """link {
        |  moduleKind = 'ESModule'
        |}
        |run {
        |  jsEnv = 'Node.js+DOM'
        |}
        |tasks.register('runNode', org.podval.tools.scalajs.ScalaJSRunTask.Main) {
        |  linkTask = tasks.named('link')
        |  jsEnv = 'Node.js'
        |}
        |""".stripMargin
    val project = write("js-two-runs-dom", "js", Seq(script))
    writeMainSource(project)
    project.buildAndFail("link") should include("`jsEnv = 'Node.js+DOM'` requires `moduleKind = 'NoModule'`")

  it should "reuse link output when toggling jsEnv between Node.js and Node.js+DOM with NoModule" in:
    val script =
      """link {
        |  moduleKind = 'NoModule'
        |}
        |run {
        |  jsEnv = providers.gradleProperty('testJsEnv').getOrElse('Node.js')
        |}
        |""".stripMargin
    val project = write("js-nomodule-cache", "js", Seq(script))
    writeMainSource(project)
    val first = project.build("link", "-PtestJsEnv=Node.js")
    first should include("> Task :link")
    first should not include "> Task :link UP-TO-DATE"
    val second = project.build("link", "-PtestJsEnv=Node.js+DOM")
    second should include("> Task :link UP-TO-DATE")

  it should "unregister a reassigned run task from the previous link task and keep project.ext clean" in:
    val script =
      """link {
        |  moduleKind = 'ESModule'
        |}
        |tasks.register('linkDom', org.podval.tools.scalajs.ScalaJSLinkTask.Main) {
        |  moduleKind = 'NoModule'
        |}
        |run {
        |  jsEnv = 'Node.js+DOM'
        |  linkTask = tasks.named('linkDom')
        |}
        |tasks.register('checkExt') {
        |  def hasExt = project.extensions.extraProperties.has('org.podval.tools.scalajs.consumerJsEnvs')
        |  doLast { println("HAS_EXT $hasExt") }
        |}
        |""".stripMargin
    val project = write("js-reassigned-dom", "js", Seq(script))
    writeMainSource(project)
    project.build("checkExt") should include("HAS_EXT false")
    project.build("link") should include("BUILD SUCCESSFUL")

  "Scala Native link" should "keep intermediates out of nativeDirectory and run cleanly with configuration cache" in:
    val script =
      """link {
        |  mainClass = 'example.Main'
        |}
        |""".stripMargin
    val project = write("native-separate-intermediates", "native", Seq(script))
    writeMainSource(project)
    val first = project.build("run")
    first should include("hello-hygiene")
    val outDir = File(project.projectDir, "build/tmp/link/out")
    val workDir = File(project.projectDir, "build/tmp/link/work")
    outDir.isDirectory shouldBe true
    workDir.isDirectory shouldBe true
    val outFiles = Option(outDir.listFiles()).map(_.map(_.getName).toSeq).getOrElse(Seq.empty)
    outFiles should have size 1
    outFiles.head should startWith("native-separate-intermediates-debug")
    outFiles.exists(name => name.endsWith(".ll") || name.endsWith(".o")) shouldBe false
    val second = project.build("run")
    second should include("Reusing configuration cache")
    second should include("hello-hygiene")

  private def checkNoResolvedConfigurations: String =
    """gradle.projectsEvaluated {
      |  def resolved = configurations.findAll {
      |    it.state == org.gradle.api.artifacts.Configuration.State.RESOLVED
      |  }.collect { it.name }.sort().join(',')
      |  println("RESOLVED_CONFIGURATIONS ${resolved}")
      |}
      |""".stripMargin

  private def write(caseName: String, backend: String, fragments: Seq[String]): TestProject =
    val testProject: TestProject = TestProject(Seq("gradle-hygiene", caseName))
    val writer = testProject.writer(None)
    writer.writeSettings(Seq(
      Fragments.settingsManagement,
      Fragments.rootProjectName(caseName),
      Fragments.includeScalaJsPluginBuild
    ))
    writer.writeProperties(Seq(Backend.property -> backend))
    writer.writeBuild(Seq(
      Fragments.applyScalaJsPlugin,
      Fragments.scalaVersion(scala3)
    ) ++ fragments)
    testProject

  private def writeMainSource(project: TestProject): Unit =
    Files.write(
      File(project.projectDir, "src/main/scala/example/Main.scala"),
      """package example
        |object Main:
        |  def main(args: Array[String]): Unit =
        |    println("hello-hygiene")
        |""".stripMargin
    )
