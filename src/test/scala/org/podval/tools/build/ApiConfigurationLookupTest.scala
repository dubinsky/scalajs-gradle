package org.podval.tools.build

import org.podval.tools.test.testproject.{Fragments, TestProject}
import org.scalatest.flatspec.AnyFlatSpec
import org.scalatest.matchers.should.Matchers

class ApiConfigurationLookupTest extends AnyFlatSpec, Matchers:
  "a java-library Scala.js project" should "read scalajs-library declared on api" in:
    val output: String = project.build("printBackendVersion")
    output should include("BACKEND_VERSION 1.22.0")
    output should include("SCALAJS_LIBRARY_COUNT 1")

  private def project: TestProject =
    val testProject: TestProject = TestProject(Seq("api-configuration-lookup"))
    val writer = testProject.writer(None)
    writer.writeSettings(Seq(
      Fragments.settingsManagement,
      Fragments.rootProjectName("api-configuration-lookup"),
      Fragments.includeScalaJsPluginBuild
    ))
    writer.writeProperties(Seq(Backend.property -> "js"))
    writer.writeBuild(Seq(
      """plugins {
        |  id 'java-library'
        |  id 'org.podval.tools.scala' version '0.0.0'
        |}
        |""".stripMargin,
      Fragments.scalaVersion(ScalaBinaryVersion.Scala3WithScala3Library.scalaVersionDefault),
      """dependencies {
        |  api 'org.scala-js:scalajs-library_2.13:1.22.0'
        |}
        |tasks.register('printBackendVersion') {
        |  def version = scalaBackend.backendVersion
        |  def count = configurations.implementation.allDependencies.count {
        |    it.group == 'org.scala-js' && it.name.startsWith('scalajs-library')
        |  }
        |  doLast {
        |    println("BACKEND_VERSION $version")
        |    println("SCALAJS_LIBRARY_COUNT $count")
        |  }
        |}
        |""".stripMargin
    ))
    testProject
