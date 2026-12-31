package org.podval.tools.nonjvm

import org.podval.tools.build.{Backend, ScalaBinaryVersion}
import org.podval.tools.test.detect.SbtTestFramework
import org.podval.tools.test.testproject.{Fragments, TestProject}
import org.podval.tools.util.{Files, Strings}
import org.scalatest.flatspec.AnyFlatSpec
import org.scalatest.matchers.should.Matchers
import java.io.File
import scala.jdk.CollectionConverters.ListHasAsScala

class ConsumerErgonomicsTest extends AnyFlatSpec, Matchers:
  private val scala3 = ScalaBinaryVersion.Scala3WithScala3Library.scalaVersionDefault

  "Strings.splitCommandLine" should "split whitespace, quotes, and escapes" in:
    Strings.splitCommandLine("") shouldBe Seq.empty[String]
    Strings.splitCommandLine("  --flag   value  ") shouldBe Seq("--flag", "value")
    Strings.splitCommandLine("""--msg "hello world" 'a b' foo\ bar""") shouldBe Seq("--msg", "hello world", "a b", "foo bar")
    Strings.splitCommandLine("""C:\foo\bar.js""") shouldBe Seq("""C:\foo\bar.js""")
    Strings.splitCommandLine("""\\server\share\file.js""") shouldBe Seq("""\\server\share\file.js""")
    Strings.splitCommandLine(""""C:\Program Files\app.js"""") shouldBe Seq("""C:\Program Files\app.js""")
    Strings.splitCommandLine("""C:\foo\bar.js\""") shouldBe Seq("""C:\foo\bar.js\""")
    Strings.splitCommandLine("""C:\\foo\\bar.js""") shouldBe Seq("""C:\\foo\\bar.js""")
    intercept[IllegalArgumentException]:
      Strings.splitCommandLine("""--msg "unterminated""")
    intercept[IllegalArgumentException]:
      Strings.splitCommandLine(""""C:\foo\"""")

  "SbtTestFramework.Options" should "copy args in copyFrom" in:
    val original = SbtTestFramework.Options()
    original.args("-oD", "-oF")
    val copied = SbtTestFramework.Options()
    copied.copyFrom(original)
    copied.getArgs.asScala.toSeq shouldBe Seq("-oD", "-oF")

  "useSbt args" should "pass custom sbt runner arguments to the test framework" in:
    val script =
      """dependencies {
        |  testImplementation scalaBackend.testFramework(org.podval.tools.test.framework.ScalaCheck)
        |}
        |test {
        |  useSbt {
        |    args('-minSuccessfulTests', '7')
        |  }
        |}
        |""".stripMargin
    val project = write("usesbt-args", "jvm", Seq(script))
    Files.write(
      File(project.projectDir, "src/test/scala/example/CountSpec.scala"),
      """package example
        |import org.scalacheck.{Properties, Prop}
        |object CountSpec extends Properties("CountSpec"):
        |  private var count: Int = 0
        |  property("counts") = Prop.forAll { (_: Int) =>
        |    count += 1
        |    println(s"SCALACHECK_EVAL_COUNT=$count")
        |    true
        |  }
        |""".stripMargin
    )
    val output = project.build("test", "--info")
    output should include("SCALACHECK_EVAL_COUNT=7")
    output should not include "SCALACHECK_EVAL_COUNT=8"

  "Named option errors" should "list allowed values" in:
    val project = write("invalid-options", "js", Seq.empty)
    val optError = project.buildAndFail("tasks", "-Porg.podval.tools.scalajs.optimization=Nope")
    optError should include("Invalid Optimization 'Nope'. Allowed values: Fast, Full.")
    val boolError = project.buildAndFail("tasks", "-Porg.podval.tools.scalajs.minify=yes")
    boolError should include("Invalid Minify 'yes'. Allowed values: true, false.")

  "unknown backend error" should "mention scalaBackend.backend in settings.gradle" in:
    val project = write("unknown-backend", "bogus", Seq.empty)
    val output = project.buildAndFail("help")
    output should include("unknown Scala backend 'bogus'")
    output should include("scalaBackend.backend")

  "scalaBackend.junit4()" should "select the matching JUnit4 artifact for each backend" in:
    for (backend, expectedArtifact) <- Seq(
      ("jvm", "com.github.sbt:junit-interface:"),
      ("js", "org.scala-js:scalajs-junit-test-runtime_2.13:"),
      ("native", "org.scala-native:junit-runtime_native0.5_3:")
    ) do
      val script =
        """def defaultJunit4 = scalaBackend.junit4()
          |def pinnedJunit4 = scalaBackend.junit4('9.9.9')
          |tasks.register('report') {
          |  def d = defaultJunit4
          |  def p = pinnedJunit4
          |  doLast {
          |    println("DEFAULT_JUNIT4 $d")
          |    println("PINNED_JUNIT4 $p")
          |  }
          |}
          |""".stripMargin
      val project = write(s"junit4-$backend", backend, Seq(script))
      val output = project.build("report")
      output should include(s"DEFAULT_JUNIT4 $expectedArtifact")
      output should include(s"PINNED_JUNIT4 ${expectedArtifact}9.9.9")

  "scalaBackend.includeDom" should "default to true and allow opting out of scalajs-dom" in:
    val reportScript =
      """tasks.register('report')
        |gradle.projectsEvaluated {
        |  def deps = configurations.implementation.allDependencies.collect { "${it.group}:${it.name}" }.sort().join(',')
        |  tasks.named('report').configure {
        |    def captured = deps
        |    doLast { println("IMPL_DEPS $captured") }
        |  }
        |}
        |""".stripMargin
    val defaultProj = write("dom-default", "js", Seq(reportScript))
    defaultProj.build("report") should include("org.scala-js:scalajs-dom_sjs1_3")

    val optOutProj = write("dom-opt-out", "js", Seq("scalaBackend.includeDom = false", reportScript))
    optOutProj.build("report") should not include "scalajs-dom"

  "Scala.js run and link" should "register run in application group, pass env and nodeArgs, and wire jsDirectory declaratively" in:
    val script =
      """link {
        |  moduleKind = 'ESModule'
        |  moduleInitializers {
        |    main {
        |      className = 'example.JsMain'
        |      mainMethodName = 'main'
        |      mainMethodHasArgs = true
        |    }
        |  }
        |}
        |dependencies {
        |  testImplementation scalaBackend.testFramework(org.podval.tools.test.framework.ScalaCheck)
        |}
        |run {
        |  environment = [ERGONOMICS_ENV: 'from-js-run']
        |  nodeArgs = ['--no-warnings']
        |}
        |test {
        |  testLogging.lifecycle {
        |    events("STANDARD_OUT")
        |  }
        |}
        |tasks.register('copyJs', Sync) {
        |  from tasks.named('link').flatMap { it.jsDirectory }
        |  into layout.buildDirectory.dir('copied-js')
        |}
        |tasks.register('checkGroup') {
        |  def runGroup = tasks.named('run').get().group
        |  doLast { println("RUN_GROUP $runGroup") }
        |}
        |""".stripMargin
    val project = write("js-ergonomics", "js", Seq(script))
    Files.write(
      File(project.projectDir, "src/main/scala/example/JsMain.scala"),
      """package example
        |import scala.scalajs.js
        |object JsMain:
        |  def main(args: Array[String]): Unit =
        |    val proc = js.Dynamic.global.process
        |    println("ENV=" + proc.env.ERGONOMICS_ENV)
        |    println("EXEC_ARGV=" + proc.execArgv.asInstanceOf[js.Array[String]].mkString(","))
        |    val execPath = proc.execPath.toString
        |    val slash = Math.max(execPath.lastIndexOf('/'), execPath.lastIndexOf('\\'))
        |    val nodeDir = execPath.substring(0, slash)
        |    val pathValue = proc.env.PATH
        |    val pathAlt = proc.env.Path
        |    val path = if !js.isUndefined(pathValue) then pathValue.toString else if !js.isUndefined(pathAlt) then pathAlt.toString else ""
        |    val separator = if execPath.contains('\\') then ";" else ":"
        |    val pathFirst = path.split(separator).headOption.getOrElse("")
        |    val child = js.Dynamic.global.require("child_process")
        |    println("NODE_DIR=" + nodeDir)
        |    println("PATH_FIRST=" + pathFirst)
        |    println("CHILD_NODE_PATH=" + child.execSync("node -p process.execPath").toString.trim)
        |""".stripMargin
    )
    project.build("checkGroup") should include("RUN_GROUP application")
    val ran = project.build("run")
    ran should include("ENV=from-js-run")
    ran should include("--no-warnings")
    val nodeDir = printedField(ran, "NODE_DIR")
    nodeDir should not be empty
    printedField(ran, "PATH_FIRST") shouldBe nodeDir
    printedField(ran, "CHILD_NODE_PATH") should startWith(nodeDir)
    Files.write(
      File(project.projectDir, "src/test/scala/example/JsPathSpec.scala"),
      """package example
        |import org.scalacheck.{Properties, Prop}
        |import scala.scalajs.js
        |object JsPathSpec extends Properties("JsPathSpec"):
        |  property("nodePath") = {
        |    val proc = js.Dynamic.global.process
        |    val execPath = proc.execPath.toString
        |    val slash = Math.max(execPath.lastIndexOf('/'), execPath.lastIndexOf('\\'))
        |    val nodeDir = execPath.substring(0, slash)
        |    val pathValue = proc.env.PATH
        |    val pathAlt = proc.env.Path
        |    val path = if !js.isUndefined(pathValue) then pathValue.toString else if !js.isUndefined(pathAlt) then pathAlt.toString else ""
        |    val separator = if execPath.contains('\\') then ";" else ":"
        |    val pathFirst = path.split(separator).headOption.getOrElse("")
        |    val child = js.Dynamic.global.require("child_process")
        |    println("TEST_NODE_DIR=" + nodeDir)
        |    println("TEST_PATH_FIRST=" + pathFirst)
        |    println("TEST_CHILD_NODE_PATH=" + child.execSync("node -p process.execPath").toString.trim)
        |    Prop(pathFirst == nodeDir)
        |  }
        |""".stripMargin
    )
    val tested = project.build("test", "--info")
    val testNodeDir = printedField(tested, "TEST_NODE_DIR")
    testNodeDir should not be empty
    printedField(tested, "TEST_PATH_FIRST") shouldBe testNodeDir
    printedField(tested, "TEST_CHILD_NODE_PATH") should startWith(testNodeDir)
    val copied = project.build("copyJs")
    copied should include("BUILD SUCCESSFUL")
    File(project.projectDir, "build/copied-js/main.js").isFile shouldBe true

  "Scala Native run" should "register in application group and support args, --args, environment, and workingDir" in:
    val script =
      """link {
        |  mainClass = 'example.NativeMain'
        |}
        |run {
        |  args = ['one', 'two']
        |  environment = [ERGONOMICS_ENV: 'from-native-run']
        |  workingDir = layout.projectDirectory.dir('workdir')
        |}
        |tasks.register('checkGroup') {
        |  def runGroup = tasks.named('run').get().group
        |  doLast { println("RUN_GROUP $runGroup") }
        |}
        |""".stripMargin
    val project = write("native-ergonomics", "native", Seq(script))
    java.nio.file.Files.createDirectories(File(project.projectDir, "workdir").toPath)
    Files.write(
      File(project.projectDir, "src/main/scala/example/NativeMain.scala"),
      """package example
        |object NativeMain:
        |  def main(args: Array[String]): Unit =
        |    println("ARGS=" + args.mkString("|"))
        |    println("ENV=" + System.getenv("ERGONOMICS_ENV"))
        |    println("HAS_PATH=" + (System.getenv("PATH") != null))
        |    println("CWD=" + java.nio.file.Paths.get("").toAbsolutePath.getFileName)
        |""".stripMargin
    )
    project.build("checkGroup") should include("RUN_GROUP application")
    val ran = project.build("run")
    ran should include("ARGS=one|two")
    ran should include("ENV=from-native-run")
    ran should include("HAS_PATH=true")
    ran should include("CWD=workdir")
    val cliArgs = project.build("run", "--args=alpha 'beta gamma'")
    cliArgs should include("ARGS=alpha|beta gamma")

  private def printedField(output: String, name: String): String =
    output.linesIterator.map(_.trim).find(_.startsWith(s"$name=")).map(_.stripPrefix(s"$name=")).getOrElse("")

  private def write(caseName: String, backend: String, fragments: Seq[String]): TestProject =
    val testProject: TestProject = TestProject(Seq("consumer-ergonomics", caseName))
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
