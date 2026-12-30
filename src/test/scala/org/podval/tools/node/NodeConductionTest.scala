package org.podval.tools.node

import org.podval.tools.build.{Backend, ScalaBinaryVersion}
import org.podval.tools.test.testproject.{Fragments, TestProject}
import org.scalatest.flatspec.AnyFlatSpec
import org.scalatest.matchers.should.Matchers

class NodeConductionTest extends AnyFlatSpec, Matchers:
  private val scala3 = ScalaBinaryVersion.Scala3WithScala3Library.scalaVersionDefault

  "nodeSetup.version" should "propagate lazily to downstream NodeProjectTasks" in:
    val script =
      """nodeSetup {
        |  version = '22.14.0'
        |}
        |tasks.register('report')
        |gradle.projectsEvaluated {
        |  def runTask = tasks.named('run').get()
        |  def nodeTask = tasks.named('node').get()
        |  def text = [
        |    'RUN_VERSION ' + runTask.version.get(),
        |    'NODE_VERSION ' + nodeTask.version.get(),
        |    'RUN_INSTALL_ROOT ' + runTask.installRoot.get().asFile.name
        |  ].join('\n').toString()
        |  tasks.named('report').configure {
        |    def captured = text
        |    doLast { println(captured) }
        |  }
        |}
        |""".stripMargin
    val project = write("node-setup-version-propagation", Seq(script))
    val output = project.build("report")
    output should include("RUN_VERSION 22.14.0")
    output should include("NODE_VERSION 22.14.0")
    output should include("RUN_INSTALL_ROOT node-v22.14.0-")

  "node task" should "treat blank version as unset and pass quoted --node-arguments with configuration cache" in:
    val script =
      """node {
        |  version = ''
        |}
        |""".stripMargin
    val project = write("node-blank-version-quoted-args", Seq(script))
    val first = project.build("node", "--node-arguments=-e \"console.log('quoted arg ok')\"")
    first should include("quoted arg ok")
    val second = project.build("node", "--node-arguments=-e \"console.log('quoted arg ok')\"")
    second should include("Reusing configuration cache")
    second should include("quoted arg ok")

  private def write(caseName: String, fragments: Seq[String]): TestProject =
    val testProject: TestProject = TestProject(Seq("node-conduction", caseName))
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
    testProject
