package org.podval.tools.scalajs

import org.gradle.testkit.runner.GradleRunner
import org.podval.tools.build.{Backend, ScalaBinaryVersion}
import org.podval.tools.test.testproject.{Fragments, ForClass, TestProject}
import org.podval.tools.util.Files
import org.scalatest.flatspec.AnyFlatSpec
import org.scalatest.matchers.should.Matchers
import scala.jdk.CollectionConverters.SeqHasAsJava
import java.io.File

// Links a tiny ES module and bundles it with Vite through a user-registered NpmRunTask.
class ViteBundleTest extends AnyFlatSpec, Matchers:
  private val scala3 = ScalaBinaryVersion.Scala3WithScala3Library.scalaVersionDefault

  "Vite" should "bundle linked ES module output" in:
    val testProject: TestProject = project()
    val first: String = build(testProject)
    assertSetupBeforeBundle(first)
    assertViteInstalled(testProject.projectDir)
    assertBundle(testProject.projectDir)

    // Configuration lists the project directory. The first execution creates node_modules,
    // package.json, and package-lock.json, so the next run stores a new entry.
    build(testProject)
    assertBundle(testProject.projectDir)

    // This run restores that entry. A reconfiguration would set the arguments from the build script again.
    val restored: String = build(testProject)
    restored should include("Reusing configuration cache")
    restored should include("npm exec vite build")
    assertBundle(testProject.projectDir)

  private def assertSetupBeforeBundle(output: String): Unit =
    val setup: Int = output.indexOf("> Task :nodeSetup")
    val bundle: Int = output.indexOf("> Task :bundle")
    setup should be >= 0
    bundle should be > setup

  private def assertViteInstalled(projectDir: File): Unit =
    val packageJson: String = Files.read(File(projectDir, "package.json")).mkString("\n")
    packageJson should include(s""""vite": "${ViteBundleTest.viteVersion}"""")

  private def assertBundle(projectDir: File): Unit =
    val bundle: File = File(projectDir, "build/bundle/bundle.js")
    assert(bundle.isFile, s"expected Vite to write ${bundle.getPath}")
    Files.read(bundle).mkString("\n") should include(ViteBundleTest.marker)

  private def project(): TestProject =
    val testProject: TestProject = TestProject(Seq("vite-bundle"))
    val writer = testProject.writer(None)
    // includeBuild reruns :scalajs-gradle:jar, and that task's inputs change between these two
    // runs, so the configuration cache stores a new entry instead of restoring the first one.
    // The plugin classpath stays fixed for this test JVM.
    writer.writeSettings(Seq(
      Fragments.settingsManagement,
      Fragments.rootProjectName("vite-bundle")
    ))
    writer.writeProperties(Seq(Backend.property -> ScalaJSBackend.sourceRoot))
    writer.writeBuild(Seq(
      """plugins {
        |  id 'org.podval.tools.scala'
        |}
        |""".stripMargin,
      Fragments.scalaVersion(scala3),
      ViteBundleTest.buildScript
    ))
    Files.write(
      file = File(testProject.projectDir, "src/main/scala/org/podval/tools/test/Hello.scala"),
      content = ViteBundleTest.hello
    )
    Files.write(
      file = File(testProject.projectDir, "vite.config.mjs"),
      content = ViteBundleTest.viteConfig
    )
    testProject

  private def build(testProject: TestProject): String =
    val jvmArguments: List[String] = TestProject.gradleJvmArgsOption(
      TestProject.nestedJvmArguments(
        daemonJvmArguments = Seq.empty,
        property = Option(System.getProperty(TestProject.nestedMaxHeapProperty)),
        environment = Option(System.getenv(TestProject.nestedMaxHeapEnvironment))
      )
    )
    GradleRunner
      .create
      .withProjectDir(testProject.projectDir)
      .withPluginClasspath()
      .withArguments((jvmArguments ++ Seq("--configuration-cache", "bundle")).asJava)
      .forwardOutput
      .build
      .getOutput

object ViteBundleTest:
  val marker: String = "vite-bundle-marker"
  val viteVersion: String = "8.4.4"

  private val hello: String =
    s"""package ${ForClass.testPackage}
       |
       |object Hello:
       |  def main(args: Array[String]): Unit =
       |    println("$marker")
       |""".stripMargin

  // npm runs in the project directory. The linked file is link.JSDirectory for the task named link.
  private val viteConfig: String =
    """import { defineConfig } from 'vite'
      |import { resolve } from 'node:path'
      |
      |export default defineConfig({
      |  build: {
      |    outDir: 'build/bundle',
      |    emptyOutDir: true,
      |    rolldownOptions: {
      |      input: resolve('build/tmp/link/js/main.js'),
      |      output: { entryFileNames: 'bundle.js' }
      |    }
      |  }
      |})
      |""".stripMargin

  private val buildScript: String =
    s"""link {
       |  moduleKind = 'ESModule'
       |  moduleInitializers {
       |    main {
       |      className = '${ForClass.testPackage}.Hello'
       |      mainMethodName = 'main'
       |      mainMethodHasArgs = true
       |    }
       |  }
       |}
       |
       |node {
       |  devModules = ['vite@$viteVersion']
       |}
       |
       |tasks.register('bundle', org.podval.tools.node.NodeTask.NpmRunTask) {
       |  dependsOn link
       |  arguments = 'exec vite build'
       |}
       |""".stripMargin
