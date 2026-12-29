package org.podval.tools.backend

import org.podval.tools.build.{Backend, ScalaBinaryVersion}
import org.podval.tools.jvm.JvmBackend
import org.podval.tools.test.testproject.{Fragments, TestProject}
import org.scalatest.flatspec.AnyFlatSpec
import org.scalatest.matchers.should.Matchers
import java.io.File

// Settings plugins resolve before the rest of settings.gradle, so includeBuild goes in pluginManagement.
class ScalaSettingsPluginTest extends AnyFlatSpec, Matchers:
  private val linkTask: String = "link - Links Scala.js code."
  private val scala3 = ScalaBinaryVersion.Scala3WithScala3Library.scalaVersionDefault

  "nodeSetup.version" should "select the distribution" in:
    val testProject: TestProject = project(caseName = "node-setup-version", backend = Some("js"))
    val buildFile: File = File(testProject.projectDir, "build.gradle")
    org.podval.tools.util.Files.write(
      buildFile,
      org.podval.tools.util.Files.read(buildFile).mkString("\n") + "\nnodeSetup { version = '26.15.1' }\n"
    )
    // --info shows the resolution line. A later run does not repeat the lifecycle "Setting up" line.
    testProject.build("nodeSetup", "--info") should include("26.15.1")

  "nodeSetup with FAIL_ON_PROJECT_REPOS" should "succeed without mutating project repositories" in:
    val testProject: TestProject = TestProject(Seq("settings-plugin", "fail-on-project-repos"))
    val writer = testProject.writer(None)
    writer.writeSettings(Seq(
      s"""pluginManagement {
         |  includeBuild '${TestProject.root.getAbsolutePath}'
         |  repositories {
         |    mavenLocal()
         |    mavenCentral()
         |    gradlePluginPortal()
         |  }
         |}
         |
         |plugins {
         |  id 'org.podval.tools.scala.settings' version '0.0.0'
         |}
         |
         |dependencyResolutionManagement {
         |  repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
         |  repositories {
         |    mavenCentral()
         |  }
         |}
         |
         |rootProject.name = 'fail-on-project-repos'
         |scalaBackend.backend = 'js'
         |""".stripMargin
    ))
    writer.writeBuild(Seq(
      """plugins {
        |  id 'org.podval.tools.scala'
        |}
        |""".stripMargin,
      Fragments.scalaVersion(scala3),
      """nodeSetup {
        |  version = '26.15.1'
        |}
        |""".stripMargin
    ))
    testProject.build("nodeSetup", "--info") should include("26.15.1")

  "custom NodeTask" should "keep arguments.set across configuration-cache reuse and run in project root" in:
    val testProject: TestProject = project(caseName = "custom-node-task", backend = Some("js"))
    org.podval.tools.util.Files.write(
      File(testProject.projectDir, "print-cwd.js"),
      "console.log('NODE_CWD=' + process.cwd());\n"
    )
    val buildFile: File = File(testProject.projectDir, "build.gradle")
    org.podval.tools.util.Files.write(
      buildFile,
      org.podval.tools.util.Files.read(buildFile).mkString("\n") +
        """
          |tasks.register('printCwd', org.podval.tools.node.NodeTask.NodeRunTask) {
          |  arguments.set('print-cwd.js')
          |}
          |""".stripMargin
    )
    val expectedCwd = s"NODE_CWD=${testProject.projectDir.getCanonicalPath}"
    val first = testProject.build("printCwd")
    first should include(expectedCwd)
    val second = testProject.build("printCwd")
    second should include(expectedCwd)

  "configuration cache" should "configure and run nodeSetup" in:
    // includeBuild of this project changes the plugin jar input, so a second run may store a new entry
    // instead of reusing the first one. Either line means the run used the configuration cache.
    val testProject: TestProject = project(caseName = "configuration-cache", backend = Some("js"))
    val ranWithCache = include("Configuration cache entry stored") or include("Reusing configuration cache")
    testProject.build("tasks", "--all") should ranWithCache
    testProject.build("nodeSetup") should ranWithCache

  "scalaBackend.backend" should "select the Scala.js backend" in:
    val output: String = project(caseName = "backend-js", backend = Some("js")).build("tasks", "--all")
    output should include(linkTask)

  "the project property" should "override scalaBackend.backend" in:
    val testProject: TestProject = project(caseName = "property-wins", backend = Some("js"))
    testProject.writer(None).writeProperties(Seq(Backend.property -> JvmBackend.name))
    testProject.build("tasks", "--all") should not include linkTask

  "includeBackendProjects" should "include backend directories and leave other directories out" in:
    val testProject: TestProject = project(
      caseName = "include",
      backend = None,
      includeCore = true,
      applyProjectPlugin = false
    )
    Seq("js", "src", "core/js", "core/src").foreach(path => File(testProject.projectDir, path).mkdirs())

    projectPaths(testProject.build("projects")) shouldBe Set(":js", ":core", ":core:core-js")

  "includeBackendProjects" should "name nested backend projects from the path" in:
    val testProject: TestProject = TestProject(Seq("settings-plugin", "unique-names"))
    val writer = testProject.writer(None)
    writer.writeSettings(Seq(
      s"""pluginManagement {
         |  includeBuild '${TestProject.root.getAbsolutePath}'
         |  repositories {
         |    mavenLocal()
         |    mavenCentral()
         |    gradlePluginPortal()
         |  }
         |}
         |
         |plugins {
         |  id 'org.podval.tools.scala.settings' version '0.0.0'
         |}
         |
         |dependencyResolutionManagement {
         |  repositories {
         |    mavenCentral()
         |  }
         |}
         |
         |rootProject.name = 'settings-backend'
         |include 'v3'
         |include 'v213'
         |scalaBackend.includeBackendProjects()
         |""".stripMargin
    ))
    Seq("v3/js", "v213/js").foreach(path => File(testProject.projectDir, path).mkdirs())

    val output: String = testProject.build("projects")
    projectPaths(output) shouldBe Set(
      ":v3",
      ":v213",
      ":v3:v3-js",
      ":v213:v213-js"
    )
    output should include("v3/js")
    output should include("v213/js")

  it should "not re-include a backend directory already included and renamed" in:
    val testProject: TestProject = TestProject(Seq("settings-plugin", "pre-renamed"))
    val writer = testProject.writer(None)
    writer.writeSettings(Seq(
      s"""pluginManagement {
         |  includeBuild '${TestProject.root.getAbsolutePath}'
         |  repositories {
         |    mavenLocal()
         |    mavenCentral()
         |    gradlePluginPortal()
         |  }
         |}
         |
         |plugins {
         |  id 'org.podval.tools.scala.settings' version '0.0.0'
         |}
         |
         |dependencyResolutionManagement {
         |  repositories {
         |    mavenCentral()
         |  }
         |}
         |
         |rootProject.name = 'pre-renamed'
         |include 'core', 'core:js'
         |project(':core:js').name = 'custom-js'
         |scalaBackend.includeBackendProjects()
         |""".stripMargin
    ))
    Seq("core/js", "core/jvm").foreach(path => File(testProject.projectDir, path).mkdirs())

    projectPaths(testProject.build("projects")) shouldBe Set(
      ":core",
      ":core:custom-js",
      ":core:core-jvm"
    )

  private def project(
    caseName: String,
    backend: Option[String],
    includeCore: Boolean = false,
    applyProjectPlugin: Boolean = true
  ): TestProject =
    val testProject: TestProject = TestProject(Seq("settings-plugin", caseName))
    val writer = testProject.writer(None)
    writer.writeSettings(Seq(settings(backend, includeCore)))
    // The settings plugin and the project plugin are the same jar. Once the settings plugin is applied,
    // the project plugin is already on the classpath with no recorded version, so a versioned request
    // is rejected. A Portal request of the same version for both ids does not hit that case.
    // This fixture applies the legacy id. The other fixtures use org.podval.tools.scala.
    if applyProjectPlugin then writer.writeBuild(Seq(
      """plugins {
        |  id 'org.podval.tools.scalajs'
        |}
        |""".stripMargin,
      Fragments.scalaVersion(scala3)
    ))
    testProject

  private def settings(backend: Option[String], includeCore: Boolean): String =
    val backendLine: String = backend.fold("")(name => s"scalaBackend.backend = '$name'")
    val includeCoreLine: String = if includeCore then "include 'core'" else ""
    val includeBackendLine: String = if includeCore then "scalaBackend.includeBackendProjects()" else ""

    // plugins {} must follow pluginManagement directly. Other statements before it are rejected.
    s"""pluginManagement {
       |  includeBuild '${TestProject.root.getAbsolutePath}'
       |  repositories {
       |    mavenLocal()
       |    mavenCentral()
       |    gradlePluginPortal()
       |  }
       |}
       |
       |plugins {
       |  id 'org.podval.tools.scala.settings' version '0.0.0'
       |}
       |
       |dependencyResolutionManagement {
       |  repositories {
       |    mavenLocal()
       |    mavenCentral()
       |  }
       |}
       |
       |${Fragments.rootProjectName("settings-backend")}
       |$includeCoreLine
       |$backendLine
       |$includeBackendLine
       |""".stripMargin

  // `projects` prints `Project ':core:core-js'`. Match whole paths.
  private def projectPaths(output: String): Set[String] = output
    .linesIterator
    .flatMap(_.split("Project '", -1).drop(1))
    .map(_.takeWhile(_ != '\''))
    .toSet
