package org.podval.tools.test.detect

import org.podval.tools.build.{Backend, ScalaBinaryVersion}
import org.podval.tools.jvm.{JUnit4Jvm, JvmBackend}
import org.podval.tools.test.testproject.{ForClass, Fragments, TestProject, TestResultsRetriever}
import org.podval.tools.util.Files
import org.scalatest.flatspec.AnyFlatSpec
import org.scalatest.matchers.should.Matchers
import java.io.File

class JUnit4MethodAnnotationTest extends AnyFlatSpec, Matchers:
  private val scala3 = ScalaBinaryVersion.Scala3WithScala3Library.scalaVersionDefault

  "JVM JUnit 4 test detection" should "discover method-annotated, inherited, and @RunWith classes" in:
    val project = TestProject(Seq("junit4-method-annotation"))
    val writer = project.writer(None)
    writer.writeSettings(Seq(
      Fragments.settingsManagement,
      Fragments.rootProjectName("junit4-method-annotation"),
      Fragments.includeScalaJsPluginBuild
    ))
    writer.writeProperties(Seq(Backend.property -> JvmBackend.name))
    writer.writeBuild(Seq(
      Fragments.applyScalaJsPlugin,
      Fragments.scalaVersion(scala3),
      s"""dependencies {
         |  testImplementation scalaBackend.testFramework(${JUnit4Jvm.getClass.getName.stripSuffix("$")})
         |}
         |""".stripMargin
    ))

    Files.write(
      File(project.projectDir, "src/test/scala/org/podval/tools/test/PlainJUnit4Test.scala"),
      """package org.podval.tools.test
        |
        |import org.junit.Assert.assertTrue
        |import org.junit.Test
        |
        |final class PlainJUnit4Test {
        |  @Test def methodOnly(): Unit = assertTrue(true)
        |}
        |""".stripMargin
    )

    Files.write(
      File(project.projectDir, "src/test/scala/org/podval/tools/test/InheritedJUnit4Test.scala"),
      """package org.podval.tools.test
        |
        |import org.junit.Assert.assertTrue
        |import org.junit.Test
        |
        |abstract class BaseJUnit4Test {
        |  @Test def inheritedMethod(): Unit = assertTrue(true)
        |}
        |
        |final class ConcreteJUnit4Test extends BaseJUnit4Test
        |""".stripMargin
    )

    Files.write(
      File(project.projectDir, "src/test/scala/org/podval/tools/test/RunWithJUnit4Test.scala"),
      """package org.podval.tools.test
        |
        |import org.junit.Assert.assertTrue
        |import org.junit.Test
        |import org.junit.runner.RunWith
        |import org.junit.runners.JUnit4
        |
        |@RunWith(classOf[JUnit4])
        |final class RunWithJUnit4Test {
        |  @Test def runWithAndMethod(): Unit = assertTrue(true)
        |}
        |
        |@RunWith(classOf[JUnit4])
        |abstract class BaseRunWithJUnit4Test
        |
        |final class InheritedRunWithJUnit4Test extends BaseRunWithJUnit4Test {
        |  @Test def subMethod(): Unit = assertTrue(true)
        |}
        |""".stripMargin
    )

    project.build("test")

    val results = TestResultsRetriever(project.projectDir).testResults(None)
    val byClass = results.map(r => r.getClassName -> r).toMap

    byClass.keySet shouldBe Set(
      s"${ForClass.testPackage}.PlainJUnit4Test",
      s"${ForClass.testPackage}.ConcreteJUnit4Test",
      s"${ForClass.testPackage}.RunWithJUnit4Test",
      s"${ForClass.testPackage}.InheritedRunWithJUnit4Test"
    )
    byClass(s"${ForClass.testPackage}.PlainJUnit4Test").getTestsCount shouldBe 1
    byClass(s"${ForClass.testPackage}.PlainJUnit4Test").getFailuresCount shouldBe 0
    byClass(s"${ForClass.testPackage}.ConcreteJUnit4Test").getTestsCount shouldBe 1
    byClass(s"${ForClass.testPackage}.ConcreteJUnit4Test").getFailuresCount shouldBe 0
    byClass(s"${ForClass.testPackage}.RunWithJUnit4Test").getTestsCount shouldBe 1
    byClass(s"${ForClass.testPackage}.RunWithJUnit4Test").getFailuresCount shouldBe 0
    byClass(s"${ForClass.testPackage}.InheritedRunWithJUnit4Test").getTestsCount shouldBe 1
    byClass(s"${ForClass.testPackage}.InheritedRunWithJUnit4Test").getFailuresCount shouldBe 0
