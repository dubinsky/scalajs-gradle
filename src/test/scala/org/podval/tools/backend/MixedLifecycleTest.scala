package org.podval.tools.backend

import org.podval.tools.build.ScalaBinaryVersion
import org.podval.tools.test.testproject.{Fragments, TestProject}
import org.podval.tools.util.Files
import org.scalatest.flatspec.AnyFlatSpec
import org.scalatest.matchers.should.Matchers
import java.io.File

class MixedLifecycleTest extends AnyFlatSpec, Matchers:
  private val scala3 = ScalaBinaryVersion.Scala3WithScala3Library.scalaVersionDefault
  private val scala213 = ScalaBinaryVersion.Scala2_13.scalaVersionDefault

  "a shared scala-common directory" should "compile as an ordinary shared root" in:
    val project = mixed("scala-common")
    Files.write(
      File(project.projectDir, "shared/build.gradle"),
      "sourceSets.main.scala.srcDir 'src/main/scala-common'\n"
    )
    Files.write(
      File(project.projectDir, "shared/src/main/scala-common/shared/Common.scala"),
      """package shared
        |object Common:
        |  def marker: Int = 4
        |""".stripMargin
    )
    Files.write(
      File(project.projectDir, "jvm/src/main/scala/jvm/Use.scala"),
      """package jvm
        |object Use:
        |  def marker: Int = shared.Common.marker
        |""".stripMargin
    )
    project.build(":jvm:compileScala")
    File(project.projectDir, "jvm/build/classes/scala/main/shared/Common.class").isFile shouldBe true

  "evaluationDependsOnChildren" should "see the parent Scala version when it is set first" in:
    val project = mixed("depends-on-children")
    Files.write(
      File(project.projectDir, "build.gradle"),
      s"""plugins {
         |  id 'org.podval.tools.scala' version '0.0.0'
         |}
         |scala.scalaVersion = '$scala3'
         |evaluationDependsOnChildren()
         |""".stripMargin
    )
    writeSharedAndJvm(project)
    project.build(":jvm:compileScala")
    File(project.projectDir, "jvm/build/classes/scala/main/shared/Shared.class").isFile shouldBe true

  "a parent afterEvaluate Scala version" should "reach the backend and the shared scala-3 root" in:
    val project = mixed("parent-after-evaluate")
    Files.write(
      File(project.projectDir, "build.gradle"),
      s"""plugins {
         |  id 'org.podval.tools.scala' version '0.0.0'
         |}
         |afterEvaluate {
         |  scala.scalaVersion = '$scala3'
         |}
         |""".stripMargin
    )
    writeSharedAndJvm(project)
    Files.write(
      File(project.projectDir, "shared/src/main/scala-3/shared/Only3.scala"),
      """package shared
        |object Only3:
        |  def marker: Int = 3
        |""".stripMargin
    )
    Files.write(
      File(project.projectDir, "jvm/src/main/scala/jvm/Use.scala"),
      """package jvm
        |object Use:
        |  def marker: Int = shared.Shared.marker + shared.Only3.marker
        |""".stripMargin
    )
    project.build(":jvm:compileScala")
    File(project.projectDir, "jvm/build/classes/scala/main/shared/Only3.class").isFile shouldBe true

  "a backend afterEvaluate Scala version" should "name the jar from that version" in:
    val project = mixed("child-after-evaluate")
    Files.write(
      File(project.projectDir, "build.gradle"),
      s"""plugins {
         |  id 'org.podval.tools.scala' version '0.0.0'
         |}
         |scala.scalaVersion = '$scala3'
         |""".stripMargin
    )
    Files.write(
      File(project.projectDir, "jvm/build.gradle"),
      s"""afterEvaluate {
         |  scala.scalaVersion = '$scala213'
         |}
         |""".stripMargin
    )
    Files.write(
      File(project.projectDir, "jvm/src/main/scala/jvm/Use.scala"),
      """package jvm
        |object Use {
        |  def marker: Int = 213
        |}
        |""".stripMargin
    )
    project.build(":jvm:jar")
    File(project.projectDir, "jvm/build/libs").list().toSeq.exists(_.contains("_2.13")) shouldBe true

  it should "fail the library recheck when dependencies already read the inherited version" in:
    val project = mixed("child-after-evaluate-recheck")
    Files.write(
      File(project.projectDir, "build.gradle"),
      s"""plugins {
         |  id 'org.podval.tools.scala' version '0.0.0'
         |}
         |scala.scalaVersion = '$scala3'
         |""".stripMargin
    )
    Files.write(
      File(project.projectDir, "jvm/build.gradle"),
      s"""dependencies {
         |  println scalaBackend.scalaVersion
         |}
         |afterEvaluate {
         |  scala.scalaVersion = '$scala213'
         |}
         |""".stripMargin
    )
    project.buildAndFail(":jvm:jar") should include("does not match scala.scalaVersion")

  "a mixed parent" should "disable processResources and test" in:
    val project = mixed("parent-disabled-tasks")
    Files.write(
      File(project.projectDir, "build.gradle"),
      s"""plugins {
         |  id 'org.podval.tools.scala' version '0.0.0'
         |}
         |scala.scalaVersion = '$scala3'
         |tasks.register('report')
         |gradle.projectsEvaluated {
         |  def text = 'PROCESS ' + tasks.named('processResources').get().enabled + '\\nTEST ' + tasks.named('test').get().enabled
         |  tasks.named('report').configure {
         |    def captured = text
         |    doLast { println captured }
         |  }
         |}
         |""".stripMargin
    )
    val output = project.build("report")
    output should include("PROCESS false")
    output should include("TEST false")

  "a backend build script" should "keep the inherited Scala version when it replaces the convention" in:
    val project = mixed("replaced-convention")
    Files.write(
      File(project.projectDir, "jvm/build.gradle"),
      """scala.scalaVersion.convention(providers.gradleProperty('missingScalaVersion'))
        |tasks.register('report') {
        |  def version = scala.scalaVersion
        |  doLast { println "VERSION ${version.get()}" }
        |}
        |""".stripMargin
    )
    val output = project.build("report")
    output should include(s"VERSION $scala3")

  "a custom archive appendix" should "keep Gradle's dash" in:
    val project = TestProject(Seq("mixed-lifecycle", "appendix"))
    val writer = project.writer(None)
    writer.writeSettings(Seq(
      Fragments.settingsManagement,
      Fragments.rootProjectName("appendix"),
      Fragments.includeScalaJsPluginBuild
    ))
    writer.writeBuild(Seq(
      Fragments.applyScalaJsPlugin,
      Fragments.scalaVersion(scala3),
      "version = '1.0'",
      "scalaBackend.useArtifactSuffix = false",
      """tasks.named('jar') {
        |  archiveAppendix = 'extra'
        |}
        |""".stripMargin
    ))
    Files.write(
      File(project.projectDir, "src/main/scala/example/Main.scala"),
      """package example
        |object Main
        |""".stripMargin
    )
    project.build("jar")
    File(project.projectDir, "build/libs/appendix-extra-1.0.jar").isFile shouldBe true

  private def mixed(caseName: String): TestProject =
    val project = TestProject(Seq("mixed-lifecycle", caseName))
    val writer = project.writer(None)
    writer.writeSettings(Seq(
      Fragments.settingsManagement,
      Fragments.rootProjectName(caseName),
      Fragments.includeScalaJsPluginBuild,
      Fragments.includeSubprojects(Seq("jvm", "shared"))
    ))
    writer.writeBuild(Seq(
      Fragments.applyScalaJsPlugin,
      Fragments.scalaVersion(scala3)
    ))
    Files.write(File(project.projectDir, "jvm/build.gradle"), "")
    Files.write(File(project.projectDir, "shared/build.gradle"), "")
    project

  private def writeSharedAndJvm(project: TestProject): Unit =
    Files.write(
      File(project.projectDir, "shared/src/main/scala/shared/Shared.scala"),
      """package shared
        |object Shared:
        |  def marker: Int = 1
        |""".stripMargin
    )
    Files.write(
      File(project.projectDir, "jvm/src/main/scala/jvm/Use.scala"),
      """package jvm
        |object Use:
        |  def marker: Int = shared.Shared.marker
        |""".stripMargin
    )
