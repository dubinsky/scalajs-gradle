package org.podval.tools.nonjvm

import org.podval.tools.build.{Backend, ScalaBinaryVersion}
import org.podval.tools.test.testproject.{Fragments, TestProject}
import org.podval.tools.util.Files
import org.scalatest.flatspec.AnyFlatSpec
import org.scalatest.matchers.should.Matchers
import java.io.File

class ExtraLinkTasksTest extends AnyFlatSpec, Matchers:
  private val scala3 = ScalaBinaryVersion.Scala3WithScala3Library.scalaVersionDefault

  "linkFull" should "keep its settings and feed runFull" in:
    val blocks = readmeBlocks("tasks.register('linkFull'")
    blocks should have size 2
    blocks.foreach(checkFullLink)

  "the README runDebug snippets" should "assign linkTask for Scala.js and Scala Native" in:
    val blocks = readmeBlocks("tasks.register('runDebug'")
    blocks should have size 2
    blocks.foreach: block =>
      block.linesIterator.toSeq should contain("  linkTask = tasks.named('link')")
      val backend = backendOf(block)
      val output = project(s"run-debug-$backend", backend, Seq(block, runDebugReport)).build("report")
      output should cacheStored
      words(output, "RUN_DEBUG_DEPS") should contain("link")

  "reassigning run.linkTask" should "replace the default link dependency without keeping link" in:
    for (backend, linkClass) <- Seq(
      ("js", "org.podval.tools.scalajs.ScalaJSLinkTask.Main"),
      ("native", "org.podval.tools.scalanative.ScalaNativeLinkTask.Main")
    ) do
      val script =
        s"""tasks.register('linkFull', $linkClass)
           |run {
           |  linkTask = tasks.named('linkFull')
           |}
           |tasks.register('report')
           |afterEvaluate {
           |  def task = tasks.named('run').get()
           |  def deps = task.taskDependencies.getDependencies(task).collect { it.name }.sort().join(' ')
           |  tasks.named('report').configure {
           |    def captured = "RUN_DEPS $$deps"
           |    doLast { println(captured) }
           |  }
           |}
           |""".stripMargin
      val output = project(s"reassign-run-$backend", backend, Seq(script)).build("report")
      output should cacheStored
      val deps = words(output, "RUN_DEPS")
      deps should contain("linkFull")
      deps should not contain "link"

  "ScalaNativeLinkTask.outputFile" should "wire declaratively to Copy without dependsOn" in:
    val script =
      """link {
        |  mainClass = 'example.Main'
        |}
        |tasks.register('copyBinary', Copy) {
        |  from tasks.named('link').flatMap { it.outputFile }
        |  into layout.buildDirectory.dir('dist')
        |}
        |tasks.register('report')
        |afterEvaluate {
        |  def copyTask = tasks.named('copyBinary').get()
        |  def deps = copyTask.taskDependencies.getDependencies(copyTask).collect { it.name }.sort().join(' ')
        |  tasks.named('report').configure {
        |    def captured = "COPY_DEPS $deps"
        |    doLast { println(captured) }
        |  }
        |}
        |""".stripMargin
    val output = project("native-copy-output", "native", Seq(script)).build("report")
    output should cacheStored
    words(output, "COPY_DEPS") should contain("link")

  private def checkFullLink(block: String): Unit =
    val backend = backendOf(block)
    val output = project(s"full-$backend", backend, Seq(block, fullReport(backend))).build("report")
    output should cacheStored
    words(output, "LINK_FULL_DEPS") should contain("classes")
    words(output, "RUN_FULL_DEPS") should contain("linkFull")
    val (label, value) = if backend == "js" then ("OPTIMIZATION", "Full") else ("MODE", "release-full")
    words(output, label) should contain(value)

  private def backendOf(block: String): String =
    if block.contains("org.podval.tools.scalajs.") then "js"
    else "native"

  private def project(caseName: String, backend: String, fragments: Seq[String]): TestProject =
    val testProject: TestProject = TestProject(Seq("extra-link", caseName))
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

  private def cacheStored =
    include("Configuration cache entry stored") or include("Reusing configuration cache")

  private def words(output: String, label: String): Seq[String] =
    val line = output.linesIterator.find(_.startsWith(label)).getOrElse(fail(s"missing $label\n$output"))
    line.stripPrefix(label).trim.split(' ').toSeq.filter(_.nonEmpty)

  // Body of each `[source,groovy]` block in README.adoc that registers this task.
  private def readmeBlocks(marker: String): Seq[String] =
    def collect(lines: Seq[String]): Seq[String] = lines match
      case Nil => Seq.empty
      case line +: tail if line == "[source,groovy]" =>
        val opened = tail.dropWhile(_ != "----")
        opened match
          case Nil => Seq.empty
          case _ +: rest =>
            val (body, after) = rest.span(_ != "----")
            val block = body.mkString("\n")
            val more = collect(after.drop(1))
            if block.contains(marker) then block +: more else more
      case _ +: tail => collect(tail)

    collect(Files.read(File(TestProject.root, "README.adoc")))

  private def fullReport(backend: String): String =
    val property = if backend == "js" then "optimization" else "mode"
    val label = if backend == "js" then "OPTIMIZATION" else "MODE"
    // afterEvaluate runs after the plugin adds backend dependencies. Realizing `classes`
    // earlier resolves runtimeClasspath and then that addition fails.
    s"""def dependencyNames(taskName) {
       |  def task = tasks.named(taskName).get()
       |  task.taskDependencies.getDependencies(task).collect { it.name }.sort().join(' ')
       |}
       |tasks.register('report')
       |afterEvaluate {
       |  def linked = tasks.named('linkFull').get()
       |  def fullDeps = dependencyNames('linkFull').toString()
       |  def setting = linked.$property.get().toString()
       |  def runDeps = dependencyNames('runFull').toString()
       |  tasks.named('report').configure {
       |    def capturedFullDeps = fullDeps
       |    def capturedSetting = setting
       |    def capturedRunDeps = runDeps
       |    doLast {
       |      println('LINK_FULL_DEPS ' + capturedFullDeps)
       |      println('$label ' + capturedSetting)
       |      println('RUN_FULL_DEPS ' + capturedRunDeps)
       |    }
       |  }
       |}
       |""".stripMargin

  private def runDebugReport: String =
    """tasks.register('report')
      |afterEvaluate {
      |  def task = tasks.named('runDebug').get()
      |  def text = ('RUN_DEBUG_DEPS ' + task.taskDependencies.getDependencies(task).collect { it.name }.sort().join(' ')).toString()
      |  tasks.named('report').configure {
      |    def captured = text
      |    doLast { println(captured) }
      |  }
      |}
      |""".stripMargin
