package org.podval.tools.nonjvm

import org.podval.tools.build.{Backend, ScalaBinaryVersion}
import org.podval.tools.test.testproject.{Fragments, TestProject}
import org.podval.tools.util.Files
import org.scalatest.flatspec.AnyFlatSpec
import org.scalatest.matchers.should.Matchers
import java.io.File

class LinkerOptionsTest extends AnyFlatSpec, Matchers:
  private val scala3 = ScalaBinaryVersion.Scala3WithScala3Library.scalaVersionDefault

  "Scala.js link" should "default the new options and derive Full from optimization" in:
    val project = write("js-defaults", "js", Seq(jsReport))
    val defaults = project.build("report")
    defaults should cacheStored
    defaults should include("OPTIMIZATION Fast")
    defaults should include("MODULE_KIND NoModule")
    defaults should include("PRETTY_PRINT false")
    defaults should include("SOURCE_MAP true")
    defaults should include("CHECK_IR false")
    defaults should include("MINIFY false")
    defaults should include("PRODUCTION_MODE false")
    defaults should include("JS_HEADER ")
    defaults should include("SMALL_MODULES_FOR ")

    val full = project.buildWithEnvironment(
      Map("SCALAJS_MODULE_KIND" -> "ESModule", "SCALAJS_PRETTY_PRINT" -> "true"),
      "report",
      "-Porg.podval.tools.scalajs.optimization=Full",
      "-Porg.podval.tools.scalajs.moduleKind=NoModule",
      "-Porg.podval.tools.scalajs.smallModulesFor=a.b, c.d"
    )
    full should include("OPTIMIZATION Full")
    full should include("MODULE_KIND NoModule")
    full should include("PRETTY_PRINT true")
    full should include("CHECK_IR true")
    full should include("MINIFY true")
    full should include("PRODUCTION_MODE true")
    full should include("SMALL_MODULES_FOR a.b,c.d")

  it should "let a task value win over a Gradle property" in:
    val project = write("js-task-wins", "js", Seq(taskWins, jsReport))
    val output = project.build(
      "report",
      "-Porg.podval.tools.scalajs.moduleKind=ESModule",
      "-Porg.podval.tools.scalajs.minify=true",
      "-Porg.podval.tools.scalajs.checkIR=false"
    )
    output should include("OPTIMIZATION Full")
    output should include("MODULE_KIND CommonJSModule")
    output should include("MINIFY false")
    output should include("CHECK_IR false")
    output should include("PRODUCTION_MODE true")
    output should include("JS_HEADER // header\\n")

  it should "let a task Fast win over a Full Gradle property" in:
    val project = write("js-fast-wins", "js", Seq(fastWins, jsReport))
    val output = project.build("report", "-Porg.podval.tools.scalajs.optimization=Full")
    output should include("OPTIMIZATION Fast")
    output should include("CHECK_IR false")
    output should include("MINIFY false")
    output should include("PRODUCTION_MODE false")

  it should "derive Full from optimization set in afterEvaluate" in:
    val project = write("js-after-evaluate-full", "js", Seq(afterEvaluateFull, jsReport))
    val output = project.build("report")
    output should include("OPTIMIZATION Full")
    output should include("CHECK_IR true")
    output should include("MINIFY true")
    output should include("PRODUCTION_MODE true")

  it should "reject an illegal optimization name" in:
    val project = write("js-invalid", "js", Seq(jsReport))
    project.buildAndFail("report", "-Porg.podval.tools.scalajs.optimization=Nope") should
      include("Invalid Optimization 'Nope'")

  it should "reject an illegal boolean property" in:
    val project = write("js-boolean-invalid", "js", Seq(jsReport))
    project.buildAndFail("report", "-Porg.podval.tools.scalajs.minify=yes") should
      include("Invalid Minify 'yes'.")

  it should "accept a boolean property in any letter case" in:
    val project = write("js-boolean-case", "js", Seq(jsReport))
    val output = project.build("report", "-Porg.podval.tools.scalajs.prettyPrint=TRUE")
    output should include("PRETTY_PRINT true")

  it should "reject Node.js+DOM with ESModule at link time" in:
    val runProject = write(
      "js-dom-esmodule-link",
      "js",
      Seq(
        """link {
          |  moduleKind = 'ESModule'
          |}
          |run {
          |  jsEnv = 'Node.js+DOM'
          |}
          |""".stripMargin
      )
    )
    writeMainSource(runProject)
    runProject.buildAndFail("link") should include("`jsEnv = 'Node.js+DOM'` requires `moduleKind = 'NoModule'`")

    val testProject = write(
      "js-dom-esmodule-testlink",
      "js",
      Seq(
        """tasks.named('linkTest') {
          |  moduleKind = 'ESModule'
          |}
          |test {
          |  jsEnv = 'Node.js+DOM'
          |}
          |""".stripMargin
      )
    )
    writeMainSource(testProject)
    writeTestSource(testProject)
    testProject.buildAndFail("linkTest") should include("`jsEnv = 'Node.js+DOM'` requires `moduleKind = 'NoModule'`")


  "Scala Native link" should "default optimize to true and name a static library" in:
    val project = write("native-defaults", "native", Seq(nativeReport))
    val defaults = project.build("report")
    defaults should cacheStored
    defaults should include("OPTIMIZE true")
    defaults should include("BUILD_TARGET library-dynamic")
    defaults should include("SANITIZER none")
    defaults should include("SOURCE_LEVEL_DEBUGGING false")
    defaults should include("SOURCE_DIRS 0")
    defaults should include("TEST_BUILD_TARGET application")
    defaults should include("OUTPUT libnative-defaults-debug.so")

    val selected = project.build(
      "report",
      "-Porg.podval.tools.scalanative.buildTarget=library-static",
      "-Porg.podval.tools.scalanative.optimize=false",
      "-Porg.podval.tools.scalanative.sanitizer=address",
      "-Porg.podval.tools.scalanative.sourceLevelDebugging=true",
      "-Porg.podval.tools.scalanative.compileOptions=-DFOO=1,-O2"
    )
    selected should include("OPTIMIZE false")
    selected should include("BUILD_TARGET library-static")
    selected should include("SANITIZER address")
    selected should include("SOURCE_LEVEL_DEBUGGING true")
    selected should include("COMPILE_OPTIONS -DFOO=1,-O2")
    selected should include("OUTPUT libnative-defaults-debug.a")

  it should "name outputFile from a Windows clang target on this host" in:
    val project = write("native-windows-target", "native", Seq(
      """link {
        |  compileOptions = ['--target=x86_64-pc-windows-gnu']
        |}
        |""".stripMargin,
      nativeReport
    ))
    val output = project.build("report")
    output should include("OUTPUT native-windows-target-debug.dll")

  it should "see sourceLevelDebugging set on the task" in:
    val project = TestProject(Seq("linker-options", "mixed-debug"))
    val writer = project.writer(None)
    writer.writeSettings(Seq(
      Fragments.settingsManagement,
      Fragments.rootProjectName("mixed-debug"),
      Fragments.includeScalaJsPluginBuild,
      "include 'native'",
      "include 'shared'"
    ))
    writer.writeBuild(Seq(
      Fragments.applyScalaJsPlugin,
      Fragments.scalaVersion(scala3),
      debugScript,
      linkDebugReport
    ))
    java.nio.file.Files.createDirectories(project.projectDir.toPath.resolve("native/src/main/scala-3"))
    java.nio.file.Files.createDirectories(project.projectDir.toPath.resolve("shared/src/main/scala"))
    java.nio.file.Files.createDirectories(project.projectDir.toPath.resolve("shared/src/main/scala-3"))
    java.nio.file.Files.createDirectories(project.projectDir.toPath.resolve("native/src/test/scala"))
    Files.write(
      File(project.projectDir, "native/src/main/scala/example/Main.scala"),
      """package example
        |object Main:
        |  def main(args: Array[String]): Unit = ()
        |""".stripMargin
    )
    val output = project.build(":native:link", ":native:linkTest")
    output should include("SOURCE_LEVEL_DEBUGGING true")
    output should cacheStored
    val sourcePaths: Seq[String] = output.linesIterator
      .find(_.startsWith("SOURCE_PATHS "))
      .getOrElse("")
      .stripPrefix("SOURCE_PATHS ")
      .split(",")
      .toSeq
      .filter(_.nonEmpty)
    sourcePaths shouldBe sourcePaths.sorted
    sourcePaths.exists(_.endsWith("native/src/main/scala-3")) shouldBe true
    sourcePaths.exists(_.endsWith("shared/src/main/scala")) shouldBe true
    sourcePaths.exists(_.endsWith("shared/src/main/scala-3")) shouldBe true
    val testPaths: Seq[String] = output.linesIterator
      .find(_.startsWith("TEST_SOURCE_PATHS "))
      .getOrElse("")
      .stripPrefix("TEST_SOURCE_PATHS ")
      .split(",")
      .toSeq
      .filter(_.nonEmpty)
    testPaths.exists(_.endsWith("native/src/main/scala-3")) shouldBe true
    testPaths.exists(_.endsWith("shared/src/main/scala")) shouldBe true
    testPaths.exists(_.endsWith("shared/src/main/scala-3")) shouldBe true
    testPaths.exists(_.endsWith("native/src/test/scala")) shouldBe true

  it should "include shared debug sources when the mixed Native build runs inside IntelliJ" in:
    val project = TestProject(
      Seq("linker-options", "mixed-debug-idea"),
      Seq("-Didea.active=true", "-Dorg.podval.tools.test.daemon=native-debug-idea")
    )
    val writer = project.writer(None)
    writer.writeSettings(Seq(
      Fragments.settingsManagement,
      Fragments.rootProjectName("mixed-debug-idea"),
      Fragments.includeScalaJsPluginBuild,
      "include 'native'",
      "include 'shared'"
    ))
    writer.writeBuild(Seq(
      Fragments.applyScalaJsPlugin,
      Fragments.scalaVersion(scala3),
      debugScript,
      linkDebugReport
    ))
    java.nio.file.Files.createDirectories(project.projectDir.toPath.resolve("native/src/main/scala-3"))
    java.nio.file.Files.createDirectories(project.projectDir.toPath.resolve("shared/src/main/scala"))
    java.nio.file.Files.createDirectories(project.projectDir.toPath.resolve("shared/src/main/scala-3"))
    java.nio.file.Files.createDirectories(project.projectDir.toPath.resolve("shared/src/test/scala"))
    java.nio.file.Files.createDirectories(project.projectDir.toPath.resolve("native/src/test/scala"))
    Files.write(
      File(project.projectDir, "native/src/main/scala/example/Main.scala"),
      """package example
        |object Main:
        |  def main(args: Array[String]): Unit = ()
        |""".stripMargin
    )
    val output = project.build(":native:link", ":native:linkTest")
    val sourcePaths: Seq[String] = output.linesIterator
      .find(_.startsWith("SOURCE_PATHS "))
      .getOrElse("")
      .stripPrefix("SOURCE_PATHS ")
      .split(",")
      .toSeq
    sourcePaths.exists(_.endsWith("shared/src/main/scala")) shouldBe true
    sourcePaths.exists(_.endsWith("shared/src/main/scala-3")) shouldBe true
    val testPaths: Seq[String] = output.linesIterator
      .find(_.startsWith("TEST_SOURCE_PATHS "))
      .getOrElse("")
      .stripPrefix("TEST_SOURCE_PATHS ")
      .split(",")
      .toSeq
    testPaths.exists(_.endsWith("shared/src/main/scala")) shouldBe true
    testPaths.exists(_.endsWith("shared/src/test/scala")) shouldBe true
    testPaths.exists(_.endsWith("native/src/test/scala")) shouldBe true

  it should "reject an illegal build target" in:
    val project = write("native-invalid", "native", Seq(nativeReport))
    project.buildAndFail("report", "-Porg.podval.tools.scalanative.buildTarget=shared") should
      include("Invalid BuildTarget 'shared'")

  it should "treat an empty mainClass as absent" in:
    val project = write("native-empty-main", "native", Seq(emptyMainClass, nativeReport))
    val output = project.build("report")
    output should include("BUILD_TARGET library-dynamic")
    output should include("MAIN_CLASS ")

  it should "see mainClass set in afterEvaluate" in:
    val project = write("native-after-evaluate-main", "native", Seq(afterEvaluateMainClass, nativeReport))
    val output = project.build("report")
    output should include("BUILD_TARGET application")
    output should include("MAIN_CLASS example.Main")

  private def cacheStored =
    include("Configuration cache entry stored") or include("Reusing configuration cache")

  private def write(caseName: String, backend: String, fragments: Seq[String]): TestProject =
    val testProject: TestProject = TestProject(Seq("linker-options", caseName))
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
        |  def main(args: Array[String]): Unit = ()
        |""".stripMargin
    )

  private def writeTestSource(project: TestProject): Unit =
    Files.write(
      File(project.projectDir, "src/test/scala/example/MainTest.scala"),
      """package example
        |class MainTest
        |""".stripMargin
    )

  private def taskWins: String =
    """link {
      |  optimization = 'Full'
      |  moduleKind = 'CommonJSModule'
      |  minify = false
      |  jsHeader = "// header\n"
      |}
      |""".stripMargin

  private def fastWins: String =
    """link {
      |  optimization = 'Fast'
      |}
      |""".stripMargin

  private def afterEvaluateFull: String =
    """afterEvaluate {
      |  link {
      |    optimization = 'Full'
      |  }
      |}
      |""".stripMargin

  private def emptyMainClass: String =
    """link {
      |  mainClass = ''
      |}
      |""".stripMargin

  private def afterEvaluateMainClass: String =
    """afterEvaluate {
      |  link {
      |    mainClass = 'example.Main'
      |  }
      |}
      |""".stripMargin

  private def debugScript: String =
    """project(':native') {
      |  link {
      |    sourceLevelDebugging = true
      |  }
      |  linkTest {
      |    sourceLevelDebugging = true
      |  }
      |}
      |""".stripMargin

  private def linkDebugReport: String =
    """project(':native') {
      |  tasks.named('link').configure {
      |    doLast {
      |      println 'SOURCE_LEVEL_DEBUGGING ' + sourceLevelDebugging.get()
      |      println 'SOURCE_PATHS ' + sourceDirectories.files.collect { it.path }.join(',')
      |    }
      |  }
      |  tasks.named('linkTest').configure {
      |    doLast {
      |      println 'TEST_SOURCE_PATHS ' + sourceDirectories.files.collect { it.path }.join(',')
      |    }
      |  }
      |}
      |""".stripMargin

  // Derived conventions are wired lazily; capture the values in projectsEvaluated, then print them.
  private def jsReport: String =
    """tasks.register('report')
      |gradle.projectsEvaluated {
      |  def linked = tasks.named('link').get()
      |  def text = [
      |    'OPTIMIZATION ' + linked.optimization.get(),
      |    'MODULE_KIND ' + linked.moduleKind.get(),
      |    'PRETTY_PRINT ' + linked.prettyPrint.get(),
      |    'SOURCE_MAP ' + linked.sourceMap.get(),
      |    'CHECK_IR ' + linked.checkIR.get(),
      |    'MINIFY ' + linked.minify.get(),
      |    'PRODUCTION_MODE ' + linked.productionMode.get(),
      |    'JS_HEADER ' + linked.jsHeader.get().replace('\n', '\\n'),
      |    'SMALL_MODULES_FOR ' + linked.smallModulesFor.get().join(',')
      |  ].join('\n').toString()
      |  tasks.named('report').configure {
      |    def captured = text
      |    doLast { println(captured) }
      |  }
      |}
      |""".stripMargin

  private def nativeReport: String =
    """tasks.register('report')
      |gradle.projectsEvaluated {
      |  def linked = tasks.named('link').get()
      |  def testLinked = tasks.named('linkTest').get()
      |  def text = [
      |    'OPTIMIZE ' + linked.optimize.get(),
      |    'BUILD_TARGET ' + linked.buildTarget.get(),
      |    'MAIN_CLASS ' + (linked.mainClass.getOrNull() ?: ''),
      |    'SANITIZER ' + linked.sanitizer.get(),
      |    'SOURCE_LEVEL_DEBUGGING ' + linked.sourceLevelDebugging.get(),
      |    'SOURCE_DIRS ' + linked.sourceDirectories.files.size(),
      |    'SOURCE_NAMES ' + linked.sourceDirectories.files.collect { it.name }.sort().join(','),
      |    'COMPILE_OPTIONS ' + linked.compileOptions.get().join(','),
      |    'OUTPUT ' + linked.outputFile.asFile.get().name,
      |    'TEST_BUILD_TARGET ' + testLinked.buildTarget.get()
      |  ].join('\n').toString()
      |  tasks.named('report').configure {
      |    def captured = text
      |    doLast { println(captured) }
      |  }
      |}
      |""".stripMargin
