package org.podval.tools.backend

import org.podval.tools.build.ScalaBinaryVersion
import org.podval.tools.test.testproject.{Fragments, TestProject}
import org.podval.tools.util.Files
import org.scalatest.flatspec.AnyFlatSpec
import org.scalatest.matchers.should.Matchers
import java.io.File

class MixedChildScalaVersionTest extends AnyFlatSpec, Matchers:
  private val scala3 = ScalaBinaryVersion.Scala3WithScala3Library.scalaVersionDefault
  private val scala213 = ScalaBinaryVersion.Scala2_13.scalaVersionDefault

  "a backend that overrides the parent Scala version" should "compile only that version's roots" in:
    val project = mixedProject
    val output = project.buildWithoutConfigurationCache(
      "report",
      ":js:compileScala",
      ":jvm:compileScala",
      ":js:compileTestScala",
      ":jvm:compileTestScala"
    )

    val jsPaths = sourcePaths(output, "JS_SOURCE_PATHS")
    jsPaths.exists(_.endsWith("js/src/main/scala-2.13")) shouldBe true
    jsPaths.exists(_.endsWith("js/src/main/scala-3")) shouldBe false
    jsPaths.exists(_.endsWith("shared/src/main/scala-2.13")) shouldBe true
    jsPaths.exists(_.endsWith("shared/src/main/scala-3")) shouldBe false
    jsPaths.exists(_.contains("/src/test/")) shouldBe false

    val jvmPaths = sourcePaths(output, "JVM_SOURCE_PATHS")
    jvmPaths.exists(_.endsWith("jvm/src/main/scala-3")) shouldBe true
    jvmPaths.exists(_.endsWith("jvm/src/main/scala-2.13")) shouldBe false
    jvmPaths.exists(_.endsWith("shared/src/main/scala-3")) shouldBe true
    jvmPaths.exists(_.endsWith("shared/src/main/scala-2.13")) shouldBe false
    jvmPaths.exists(_.contains("/src/test/")) shouldBe false

    val jsTestPaths = sourcePaths(output, "JS_TEST_SOURCE_PATHS")
    jsTestPaths.exists(_.endsWith("shared/src/test/scala-2.13")) shouldBe true
    jsTestPaths.exists(_.endsWith("shared/src/test/scala-3")) shouldBe false
    jsTestPaths.exists(_.contains("/src/main/")) shouldBe false

    val jvmTestPaths = sourcePaths(output, "JVM_TEST_SOURCE_PATHS")
    jvmTestPaths.exists(_.endsWith("shared/src/test/scala-3")) shouldBe true
    jvmTestPaths.exists(_.endsWith("shared/src/test/scala-2.13")) shouldBe false
    jvmTestPaths.exists(_.contains("/src/main/")) shouldBe false

    val jsResources = sourcePaths(output, "JS_RESOURCE_PATHS")
    jsResources.exists(isParentResource(_, "2.13")) shouldBe true
    jsResources.exists(isParentResource(_, "3")) shouldBe false
    jsResources.exists(_.endsWith("shared/src/main/resources-2.13")) shouldBe true
    jsResources.exists(_.endsWith("shared/src/main/resources-3")) shouldBe false
    jsResources.exists(_.contains("/src/test/")) shouldBe false

    val jvmResources = sourcePaths(output, "JVM_RESOURCE_PATHS")
    jvmResources.exists(isParentResource(_, "3")) shouldBe true
    jvmResources.exists(isParentResource(_, "2.13")) shouldBe false
    jvmResources.exists(_.endsWith("shared/src/main/resources-3")) shouldBe true
    jvmResources.exists(_.endsWith("shared/src/main/resources-2.13")) shouldBe false
    jvmResources.exists(_.contains("/src/test/")) shouldBe false

    val jsTestResources = sourcePaths(output, "JS_TEST_RESOURCE_PATHS")
    jsTestResources.exists(_.endsWith("shared/src/test/resources-2.13")) shouldBe true
    jsTestResources.exists(_.endsWith("shared/src/test/resources-3")) shouldBe false
    jsTestResources.exists(_.contains("/src/main/")) shouldBe false

    val jvmTestResources = sourcePaths(output, "JVM_TEST_RESOURCE_PATHS")
    jvmTestResources.exists(_.endsWith("shared/src/test/resources-3")) shouldBe true
    jvmTestResources.exists(_.endsWith("shared/src/test/resources-2.13")) shouldBe false
    jvmTestResources.exists(_.contains("/src/main/")) shouldBe false

  private def mixedProject: TestProject =
    val testProject: TestProject = TestProject(Seq("mixed-child-scala", "override"))
    val writer = testProject.writer(None)
    writer.writeSettings(Seq(
      Fragments.settingsManagement,
      Fragments.rootProjectName("override"),
      Fragments.includeScalaJsPluginBuild,
      Fragments.includeSubprojects(Seq("js", "jvm", "shared"))
    ))
    writer.writeBuild(Seq(
      Fragments.applyScalaJsPlugin,
      Fragments.scalaVersion(scala3),
      report
    ))
    Files.write(File(testProject.projectDir, "js/build.gradle"), s"scala.scalaVersion = '$scala213'\n")
    Files.write(File(testProject.projectDir, "jvm/build.gradle"), "")
    Files.write(File(testProject.projectDir, "shared/build.gradle"), "")
    writeSources(testProject.projectDir)
    testProject

  private def writeSources(root: File): Unit =
    Files.write(
      File(root, "js/src/main/scala/example/Js.scala"),
      """package example
        |object Js {
        |  def marker: Int = Shared.marker + Only213.marker
        |}
        |""".stripMargin
    )
    Files.write(
      File(root, "js/src/main/scala-2.13/example/Only213.scala"),
      """package example
        |object Only213 {
        |  def marker: Int = 213
        |}
        |""".stripMargin
    )
    Files.write(
      File(root, "js/src/main/scala-3/example/Only3.scala"),
      """package example
        |object Only3:
        |  inline def marker: Int = 3
        |""".stripMargin
    )
    Files.write(
      File(root, "jvm/src/main/scala/example/Jvm.scala"),
      """package example
        |object Jvm:
        |  def marker: Int = Shared.marker + Only3.marker
        |""".stripMargin
    )
    Files.write(
      File(root, "jvm/src/main/scala-3/example/Only3.scala"),
      """package example
        |object Only3:
        |  inline def marker: Int = 3
        |""".stripMargin
    )
    Files.write(
      File(root, "jvm/src/main/scala-2.13/example/Only213.scala"),
      """package example
        |object Only213 {
        |  def marker: Int = 213
        |}
        |""".stripMargin
    )
    Files.write(
      File(root, "shared/src/main/scala/example/Shared.scala"),
      """package example
        |object Shared {
        |  def marker: Int = 1
        |}
        |""".stripMargin
    )
    Files.write(
      File(root, "shared/src/main/scala-3/example/SharedOnly3.scala"),
      """package example
        |object SharedOnly3:
        |  inline def marker: Int = 3
        |""".stripMargin
    )
    Files.write(
      File(root, "shared/src/main/scala-2.13/example/SharedOnly213.scala"),
      """package example
        |object SharedOnly213 {
        |  def marker: Int = 213
        |}
        |""".stripMargin
    )
    // No plain resources directory: the backend must still attach the matching resources- root.
    Files.write(File(root, "src/main/resources-3/Parent.properties"), "3\n")
    Files.write(File(root, "src/main/resources-2.13/Parent.properties"), "2.13\n")
    Files.write(File(root, "shared/src/main/resources-3/Shared.properties"), "3\n")
    Files.write(File(root, "shared/src/main/resources-2.13/Shared.properties"), "2.13\n")
    // Version-specific test roots must stay on test and never bleed into main.
    Files.write(
      File(root, "shared/src/test/scala-3/example/SharedTestOnly3.scala"),
      """package example
        |object SharedTestOnly3:
        |  inline def marker: Int = 30
        |""".stripMargin
    )
    Files.write(
      File(root, "shared/src/test/scala-2.13/example/SharedTestOnly213.scala"),
      """package example
        |object SharedTestOnly213 {
        |  def marker: Int = 2130
        |}
        |""".stripMargin
    )
    Files.write(File(root, "shared/src/test/resources-3/SharedTest.properties"), "3\n")
    Files.write(File(root, "shared/src/test/resources-2.13/SharedTest.properties"), "2.13\n")
 
  private def sourcePaths(output: String, label: String): Set[String] =
    output.linesIterator
      .find(_.startsWith(label))
      .getOrElse(fail(s"missing $label\n$output"))
      .stripPrefix(label)
      .trim
      .split(',')
      .map(_.replace('\\', '/'))
      .toSet

  private def isParentResource(path: String, suffix: String): Boolean =
    path.endsWith(s"/src/main/resources-$suffix") &&
      !path.contains("/shared/") &&
      !path.contains("/js/") &&
      !path.contains("/jvm/")

  private def report: String =
    """tasks.register('report')
      |gradle.projectsEvaluated {
      |  def scalaPaths = { projectPath, sourceSetName ->
      |    project(projectPath).sourceSets[sourceSetName].scala.srcDirs.collect { it.path }.sort().join(',')
      |  }
      |  def resourcePaths = { projectPath, sourceSetName ->
      |    project(projectPath).sourceSets[sourceSetName].resources.srcDirs.collect { it.path }.sort().join(',')
      |  }
      |  def text = [
      |    'JS_SOURCE_PATHS ' + scalaPaths(':js', 'main'),
      |    'JVM_SOURCE_PATHS ' + scalaPaths(':jvm', 'main'),
      |    'JS_TEST_SOURCE_PATHS ' + scalaPaths(':js', 'test'),
      |    'JVM_TEST_SOURCE_PATHS ' + scalaPaths(':jvm', 'test'),
      |    'JS_RESOURCE_PATHS ' + resourcePaths(':js', 'main'),
      |    'JVM_RESOURCE_PATHS ' + resourcePaths(':jvm', 'main'),
      |    'JS_TEST_RESOURCE_PATHS ' + resourcePaths(':js', 'test'),
      |    'JVM_TEST_RESOURCE_PATHS ' + resourcePaths(':jvm', 'test')
      |  ].join('\n')
      |  tasks.named('report').configure {
      |    def captured = text
      |    doLast { println(captured) }
      |  }
      |}
      |""".stripMargin
