package org.podval.tools.test.testproject

import org.podval.tools.build.{Backend, ScalaBinaryVersion, ScalaLibrary}
import org.podval.tools.jvm.{JUnit4Jvm, JvmBackend}
import org.scalatest.flatspec.AnyFlatSpec
import org.scalatest.matchers.should.Matchers

class CommandLineIncludeTest extends AnyFlatSpec, Matchers:
  private val scala3 = ScalaBinaryVersion.Scala3WithScala3Library.scalaVersionDefault
  private val included = s"${ForClass.testPackage}.IncludedByCommandLine"
  private val excluded = s"${ForClass.testPackage}.ExcludedByCommandLine"

  "Gradle --tests" should "run only the named class" in:
    val project = TestProject(Seq("command-line-tests", "included"))
    val writer = project.writer(None)
    writer.writeSettings(Seq(
      Fragments.settingsManagement,
      Fragments.rootProjectName(project.projectNameString),
      Fragments.includeScalaJsPluginBuild
    ))
    writer.writeProperties(Seq(Backend.property -> JvmBackend.name))
    writer.writeBuild(Seq(
      Fragments.applyScalaJsPlugin,
      Fragments.scalaJavaVersion,
      Fragments.scalaVersion(scala3),
      Fragments.dependencies(
        implementation = Seq.empty,
        testImplementation = Seq(JUnit4Jvm.withVersion(
          backend = JvmBackend,
          scalaLibrary = ScalaLibrary.fromScalaVersion(scala3),
          version = None
        ).dependencyNotation)
      )
    ))
    writer.writeSources(Seq(sources))

    val names: Seq[String] = project.testPassing(Seq(included)).testResults(None).map(_.getClassName)
    names should contain(included)
    names shouldNot contain(excluded)

    val wildcardNames: Seq[String] = project.testPassing(Seq("*IncludedByCommandLine")).testResults(None).map(_.getClassName)
    wildcardNames should contain(included)
    wildcardNames shouldNot contain(excluded)

  "Gradle excludeTestsMatching" should "exclude only classes matching a leading wildcard" in:
    val project = TestProject(Seq("command-line-tests", "excluded-wildcard"))
    val writer = project.writer(None)
    writer.writeSettings(Seq(
      Fragments.settingsManagement,
      Fragments.rootProjectName(project.projectNameString),
      Fragments.includeScalaJsPluginBuild
    ))
    writer.writeProperties(Seq(Backend.property -> JvmBackend.name))
    writer.writeBuild(Seq(
      Fragments.applyScalaJsPlugin,
      Fragments.scalaJavaVersion,
      Fragments.scalaVersion(scala3),
      Fragments.dependencies(
        implementation = Seq.empty,
        testImplementation = Seq(JUnit4Jvm.withVersion(
          backend = JvmBackend,
          scalaLibrary = ScalaLibrary.fromScalaVersion(scala3),
          version = None
        ).dependencyNotation)
      ),
      """test {
        |  filter {
        |    excludeTestsMatching '*ExcludedByCommandLine'
        |  }
        |}
        |""".stripMargin
    ))
    writer.writeSources(Seq(sources))

    val names: Seq[String] = project.testPassing(Seq.empty).testResults(None).map(_.getClassName)
    names should contain(included)
    names shouldNot contain(excluded)

  private val sources: Fixture = new Fixture(
    framework = JUnit4Jvm,
    testSources = Seq(
      SourceFile(
        "IncludedByCommandLine",
        """import org.junit.Test
          |@Test
          |final class IncludedByCommandLine {
          |  @Test def passes(): Unit = ()
          |}
          |""".stripMargin
      ),
      SourceFile(
        "ExcludedByCommandLine",
        """import org.junit.Test
          |@Test
          |final class ExcludedByCommandLine {
          |  @Test def passes(): Unit = ()
          |}
          |""".stripMargin
      )
    )
  ):
    override def checks(feature: Feature): Seq[ForClass] = Seq.empty
