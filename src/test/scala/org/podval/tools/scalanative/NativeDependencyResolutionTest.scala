package org.podval.tools.scalanative

import org.podval.tools.build.{Backend, ScalaBinaryVersion}
import org.podval.tools.test.framework.MUnit
import org.podval.tools.test.testproject.{Fragments, TestProject}
import org.scalatest.flatspec.AnyFlatSpec
import org.scalatest.matchers.should.Matchers

class NativeDependencyResolutionTest extends AnyFlatSpec, Matchers:
  "mismatchedNativeModule" should "reject a Scala Native artifact for another Scala binary version" in:
    ScalaNativeBackend.mismatchedNativeModule("nativelib_native0.5_2.13", "3", "3") shouldBe true
    ScalaNativeBackend.mismatchedNativeModule("nativelib_native0.5_3", "3", "3") shouldBe false
    ScalaNativeBackend.mismatchedNativeModule("nativelib_native0.5_3", "2.13", "2.13") shouldBe true
    ScalaNativeBackend.mismatchedNativeModule("tools_2.12", "3", "3") shouldBe false
    ScalaNativeBackend.mismatchedNativeModule("scalalib_native0.5_2.13", "3", "2.13") shouldBe false
    ScalaNativeBackend.mismatchedNativeModule("scalalib_native0.5_2.13", "3", "3") shouldBe true

  "a Scala 3 native project" should "keep MUnit 1.3.7 from resolving Scala 2.13 native libraries" in:
    val scala3 = ScalaBinaryVersion.Scala3WithScala3Library.scalaVersionDefault
    val testProject: TestProject = TestProject(Seq("native-munit-resolution"))
    val writer = testProject.writer(None)
    writer.writeSettings(Seq(
      Fragments.settingsManagement,
      Fragments.rootProjectName("native-munit-resolution"),
      Fragments.includeScalaJsPluginBuild
    ))
    writer.writeProperties(Seq(Backend.property -> ScalaNativeBackend.name))
    writer.writeBuild(Seq(
      Fragments.applyScalaJsPlugin,
      Fragments.scalaJavaVersion,
      Fragments.scalaVersion(scala3),
      Fragments.dependencies(
        implementation = Seq.empty,
        testImplementation = Seq(s"org.scalameta:munit_native0.5_3:${MUnit.dependency.versionDefault}")
      )
    ))
    val output: String = testProject.build("dependencies", "--configuration", "testRuntimeClasspath")
    output should include("org.scala-native:nativelib_native0.5_3")
    output should include("org.portable-scala:portable-scala-reflect_native0.5_2.13")
    output should not include "org.scala-native:nativelib_native0.5_2.13"
    output should not include "org.scala-native:javalib_native0.5_2.13"
    output should not include "org.scala-native:scalalib_native0.5_2.13"
