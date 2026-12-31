package org.podval.tools.build

import org.podval.tools.test.testproject.{Fragments, TestProject}
import org.scalatest.flatspec.AnyFlatSpec
import org.scalatest.matchers.should.Matchers

class JvmDependencyFindTest extends AnyFlatSpec, Matchers:
  "a Scala Native project" should "configure when an unrelated dependency version contains +" in:
    val output: String = project(
      "plus-version",
      "implementation 'com.example:lib:0.1.0+12-abcdef'"
    ).build("help")
    output should include("BUILD SUCCESSFUL")

  it should "read a compound Scala Native library version" in:
    val output: String = project(
      "compound-library",
      "implementation 'org.scala-native:scalalib_native0.5_2.13:2.13.18+0.5.13'"
    ).build("printBackendVersion")
    output should include("BACKEND_VERSION 0.5.13")
    output should include("SCALALIB 2.13.18+0.5.13")
    output should not include "0.5.14"

  private def project(caseName: String, dependency: String): TestProject =
    val testProject: TestProject = TestProject(Seq("jvm-dependency-find", caseName))
    val writer = testProject.writer(None)
    writer.writeSettings(Seq(
      Fragments.settingsManagement,
      Fragments.rootProjectName(s"jvm-dependency-$caseName"),
      Fragments.includeScalaJsPluginBuild
    ))
    writer.writeProperties(Seq(Backend.property -> "native"))
    writer.writeBuild(Seq(
      Fragments.applyScalaJsPlugin,
      Fragments.scalaVersion(ScalaBinaryVersion.Scala2_13.scalaVersionDefault),
      s"""dependencies {
         |  $dependency
         |}
         |tasks.register('printBackendVersion') {
         |  def version = scalaBackend.backendVersion
         |  def libs = configurations.implementation.allDependencies.findAll {
         |    it.group == 'org.scala-native' && it.name.startsWith('scalalib')
         |  }.collect { it.version }.sort().join(',')
         |  doLast {
         |    println("BACKEND_VERSION $$version")
         |    println("SCALALIB $$libs")
         |  }
         |}
         |""".stripMargin
    ))
    testProject
