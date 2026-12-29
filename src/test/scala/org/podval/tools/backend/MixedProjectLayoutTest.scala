package org.podval.tools.backend

import org.podval.tools.test.testproject.{Fragments, TestProject}
import org.scalatest.flatspec.AnyFlatSpec
import org.scalatest.matchers.should.Matchers
import java.io.File

class MixedProjectLayoutTest extends AnyFlatSpec, Matchers:
  "unincluded share directories" should "be ignored" in:
    val project = mixedProject(
      caseName = "unincluded-shares",
      includes = Seq("js", "jvm"),
      extraDirectories = Seq("shared-js", "js-native")
    )
    val output = project.buildWithoutConfigurationCache("--info", "help")
    output should include("using Scala backends")
    output should include("Scala.js")
    output should include("JVM")

  "an included partial share" should "still be classified" in:
    val project = mixedProject(
      caseName = "included-share",
      includes = Seq("js", "native", "js-native"),
      extraDirectories = Seq.empty
    )
    val output = project.buildWithoutConfigurationCache("--info", ":js:help")
    output should include("using Scala backends")
    output should include("[+js-native]")

  "an included invalid share name" should "fail on the mixed parent" in:
    val project = mixedProject(
      caseName = "included-shared-js",
      includes = Seq("js", "jvm", "shared-js"),
      extraDirectories = Seq.empty
    )
    project.buildAndFail("help") should include("shared source root 'shared-js'")

  "direct backend lookup" should "pick the direct child even when a nested subproject has the same directory name" in:
    val testProject: TestProject = TestProject(Seq("mixed-layout", "nested-same-dir"))
    val writer = testProject.writer(None)
    writer.writeSettings(Seq(
      Fragments.settingsManagement,
      Fragments.rootProjectName("nested-same-dir"),
      Fragments.includeScalaJsPluginBuild,
      "include 'js', 'jvm', 'nested', 'nested:js'",
      "project(':nested:js').name = 'nested-js'"
    ))
    writer.writeBuild(Seq(
      Fragments.applyScalaJsPlugin,
      Fragments.scalaVersion(org.podval.tools.build.ScalaBinaryVersion.Scala3WithScala3Library.scalaVersionDefault)
    ))
    Seq("js", "jvm", "nested", "nested/js").foreach: directory =>
      org.podval.tools.util.Files.write(File(testProject.projectDir, s"$directory/build.gradle"), Seq.empty)
    val output = testProject.buildWithoutConfigurationCache("--info", ":js:help")
    output should include("using Scala backend Scala.js")

  private def mixedProject(
    caseName: String,
    includes: Seq[String],
    extraDirectories: Seq[String]
  ): TestProject =
    val testProject: TestProject = TestProject(Seq("mixed-layout", caseName))
    val writer = testProject.writer(None)
    writer.writeSettings(Seq(
      Fragments.settingsManagement,
      Fragments.rootProjectName(caseName),
      Fragments.includeScalaJsPluginBuild,
      Fragments.includeSubprojects(includes)
    ))
    writer.writeBuild(Seq(
      Fragments.applyScalaJsPlugin,
      Fragments.scalaVersion(org.podval.tools.build.ScalaBinaryVersion.Scala3WithScala3Library.scalaVersionDefault)
    ))
    includes.foreach: directory =>
      // Parent apply puts the plugin on the child classpath. An empty script avoids a second versioned request.
      org.podval.tools.util.Files.write(File(testProject.projectDir, s"$directory/build.gradle"), Seq.empty)
    extraDirectories.foreach: directory =>
      File(testProject.projectDir, directory).mkdirs()
    testProject
