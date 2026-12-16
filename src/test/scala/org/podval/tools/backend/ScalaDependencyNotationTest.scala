package org.podval.tools.backend

import org.podval.tools.build.{Backend, ScalaBinaryVersion}
import org.podval.tools.scalajs.ScalaJSBackend
import org.podval.tools.test.testproject.{Fragments, TestProject}
import org.podval.tools.util.Files
import org.scalatest.flatspec.AnyFlatSpec
import org.scalatest.matchers.should.Matchers
import java.io.File

// The closure's return value is the dependency that gets versioned.
// A callback that drops that value still configures, and the notation keeps the backend suffix.
class ScalaDependencyNotationTest extends AnyFlatSpec, Matchers:
  private val scala3 = ScalaBinaryVersion.Scala3WithScala3Library.scalaVersionDefault
  private val version: String = "1.2.3"
  private val sjs: String = ScalaJSBackend.artifactSuffix.get
  private val scala3Prefix: String = ScalaBinaryVersion.Scala3WithScala3Library.prefix.toString
  private val scala2Prefix: String = ScalaBinaryVersion.Scala2_13.prefix.toString

  private val plain: String = notation("widget", s"_${sjs}_$scala3Prefix")
  private val transformed: String = notation("widget", s"_$scala2Prefix")
  private val pluginPlain: String = notation("plugin", s"_$scala3Prefix")
  private val pluginTransformed: String = notation("plugin", s"_$scala2Prefix")

  "a Groovy closure" should "return the transformed notation" in:
    val output: String = project("groovy").build("notations")
    value(output, "plain") shouldBe plain
    value(output, "closure") shouldBe transformed
    value(output, "pluginPlain") shouldBe pluginPlain
    value(output, "pluginClosure") shouldBe pluginTransformed

  "a Kotlin lambda" should "return the same notation" in:
    val output: String = project("kotlin").build("notations")
    value(output, "plain") shouldBe plain
    value(output, "lambda") shouldBe transformed
    value(output, "closure") shouldBe transformed
    value(output, "pluginPlain") shouldBe pluginPlain
    value(output, "pluginLambda") shouldBe pluginTransformed
    value(output, "pluginClosure") shouldBe pluginTransformed

  private def notation(artifact: String, suffix: String): String =
    s"org.example:$artifact$suffix:$version"

  private def value(output: String, key: String): String =
    val prefix: String = s"NOTATION $key="
    output.linesIterator.filter(_.startsWith(prefix)).toList match
      case List(line) => line.drop(prefix.length)
      case lines => fail(s"expected one '$prefix' line, found $lines")

  private def project(kind: String): TestProject =
    val testProject: TestProject = TestProject(Seq("scala-dependency", kind))
    val writer = testProject.writer(None)
    writer.writeSettings(Seq(
      Fragments.settingsManagement,
      Fragments.rootProjectName(s"notations-$kind"),
      Fragments.includeScalaJsPluginBuild
    ))
    writer.writeProperties(Seq(Backend.property -> ScalaJSBackend.name))
    kind match
      case "groovy" => writer.writeBuild(Seq(groovyBuild))
      case "kotlin" => Files.write(File(testProject.projectDir, "build.gradle.kts"), kotlinBuild)
    testProject

  private def groovyBuild: String =
    s"""plugins {
       |  id 'org.podval.tools.scala' version '0.0.0'
       |}
       |
       |${Fragments.scalaVersion(scala3)}
       |
       |def plain = scalaBackend.scalaDependency('org.example', 'widget', '$version')
       |def closure = scalaBackend.scalaDependency('org.example', 'widget', '$version', { it.scala2().jvm() })
       |def pluginPlain = scalaBackend.pluginDependency('org.example', 'plugin', '$version')
       |def pluginClosure = scalaBackend.pluginDependency('org.example', 'plugin', '$version', { it.scala2() })
       |
       |tasks.register('notations') {
       |  doLast {
       |    println('NOTATION plain=' + plain)
       |    println('NOTATION closure=' + closure)
       |    println('NOTATION pluginPlain=' + pluginPlain)
       |    println('NOTATION pluginClosure=' + pluginClosure)
       |  }
       |}
       |""".stripMargin

  private def kotlinBuild: String =
    s"""import org.gradle.kotlin.dsl.KotlinClosure1
       |import org.podval.tools.build.ScalaDependency
       |
       |plugins {
       |  id("org.podval.tools.scala") version "0.0.0"
       |}
       |
       |scala {
       |  scalaVersion.set("${scala3.version}")
       |}
       |
       |val plain = scalaBackend.scalaDependency("org.example", "widget", "$version")
       |val lambda = scalaBackend.scalaDependency("org.example", "widget", "$version") { it.scala2().jvm() }
       |val closure = scalaBackend.scalaDependency(
       |  "org.example",
       |  "widget",
       |  "$version",
       |  KotlinClosure1<ScalaDependency, ScalaDependency>({ scala2().jvm() })
       |)
       |val pluginPlain = scalaBackend.pluginDependency("org.example", "plugin", "$version")
       |val pluginLambda = scalaBackend.pluginDependency("org.example", "plugin", "$version") { it.scala2() }
       |val pluginClosure = scalaBackend.pluginDependency(
       |  "org.example",
       |  "plugin",
       |  "$version",
       |  KotlinClosure1<ScalaDependency, ScalaDependency>({ scala2() })
       |)
       |
       |val lines = listOf(
       |  "NOTATION plain=" + plain,
       |  "NOTATION lambda=" + lambda,
       |  "NOTATION closure=" + closure,
       |  "NOTATION pluginPlain=" + pluginPlain,
       |  "NOTATION pluginLambda=" + pluginLambda,
       |  "NOTATION pluginClosure=" + pluginClosure
       |).map { it.toString() }
       |
       |tasks.register("notations") {
       |  val captured = lines
       |  doLast {
       |    captured.forEach { println(it) }
       |  }
       |}
       |""".stripMargin
