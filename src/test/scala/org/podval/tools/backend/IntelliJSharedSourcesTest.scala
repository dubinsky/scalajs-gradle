package org.podval.tools.backend

import org.podval.tools.build.ScalaBinaryVersion
import org.podval.tools.test.testproject.{Fragments, TestProject}
import org.podval.tools.util.Files
import org.scalatest.flatspec.AnyFlatSpec
import org.scalatest.matchers.should.Matchers
import scala.jdk.CollectionConverters.EnumerationHasAsScala
import java.io.File
import java.util.zip.ZipFile

class IntelliJSharedSourcesTest extends AnyFlatSpec, Matchers:
  private val scala3 = ScalaBinaryVersion.Scala3WithScala3Library.scalaVersionDefault
  private val scala213 = ScalaBinaryVersion.Scala2_13.scalaVersionDefault

  "a command-line mixed build" should "attach shared directories during configuration and compile them" in:
    val project = mixedProject("cli-shared", ideaActive = false, extraSharedSrcDir = false)
    val output = project.build("--info", "report")
    output should include("using Scala backend JVM")
    output should not include "[IJ]"
    output should cacheStored
    hasDir(output, "CONFIG_SCALA", "shared/src/main/scala") shouldBe true
    hasDir(output, "CONFIG_SCALA", "shared/src/main/scala-3") shouldBe true
    hasDir(output, "CONFIG_RESOURCES", "shared/src/main/resources") shouldBe true
    hasDir(output, "CONFIG_TEST_SCALA", "shared/src/test/scala") shouldBe true
    compiled(project, "shared/Shared.class") shouldBe true
    compiled(project, "shared/Only3.class") shouldBe true
    compiled(project, "jvm/Use.class") shouldBe true
    compiledTest(project, "shared/SharedTest.class") shouldBe true
    compiledTest(project, "jvm/UseTest.class") shouldBe true
    resourceCopied(project) shouldBe true

  it should "copy a shared directory added as a String srcDir" in:
    val project = mixedProject("cli-string-srcdir", ideaActive = false, extraSharedSrcDir = true)
    val output = project.build("report")
    output should cacheStored
    hasDir(output, "CONFIG_SCALA", "shared/src/main/common") shouldBe true
    compiled(project, "shared/Extra.class") shouldBe true
    compiled(project, "jvm/Use.class") shouldBe true

  "an IntelliJ mixed build" should "keep shared directories off the backend source set through projectsEvaluated" in:
    val project = mixedProject("idea-shared", ideaActive = true, extraSharedSrcDir = false)
    val first = project.build("--info", "report")
    first should include("[IJ]")
    first should cacheStored
    hasDir(first, "CONFIG_SCALA", "shared/src/main/scala") shouldBe false
    hasDir(first, "CONFIG_SCALA", "shared/src/main/scala-3") shouldBe false
    hasDir(first, "CONFIG_RESOURCES", "shared/src/main/resources") shouldBe false
    hasDir(first, "CONFIG_TEST_SCALA", "shared/src/test/scala") shouldBe false
    compiled(project, "shared/Shared.class") shouldBe true
    compiled(project, "shared/Only3.class") shouldBe true
    compiled(project, "jvm/Use.class") shouldBe true
    compiledTest(project, "shared/SharedTest.class") shouldBe true
    compiledTest(project, "jvm/UseTest.class") shouldBe true
    resourceCopied(project) shouldBe true

    writeUse(project, extra = false, marker = 2)
    Files.write(
      File(project.projectDir, "jvm/src/main/scala/jvm/UseAgain.scala"),
      """package jvm
        |
        |object UseAgain:
        |  def marker: Int = Use.marker
        |""".stripMargin
    )
    val second = project.build("--info", "report")
    second should include("Reusing configuration cache")
    compiled(project, "shared/Shared.class") shouldBe true
    compiled(project, "jvm/Use.class") shouldBe true
    compiled(project, "jvm/UseAgain.class") shouldBe true

  it should "package shared sources and resources into jar, sourcesJar, and testSourcesJar without duplicates" in:
    val project = mixedProject("idea-archives", ideaActive = true, extraSharedSrcDir = false)
    Files.write(
      File(project.projectDir, "jvm/build.gradle"),
      """java {
        |  withSourcesJar()
        |}
        |tasks.register('testSourcesJar', Jar) {
        |  archiveClassifier = 'test-sources'
        |  from sourceSets.test.allSource
        |}
        |""".stripMargin
    )
    Files.write(File(project.projectDir, "shared/src/test/resources/shared-test.txt"), "shared-test\n")

    val output = project.build(":jvm:jar", ":jvm:sourcesJar", ":jvm:testSourcesJar")
    output should cacheStored

    val libsDir = File(project.projectDir, "jvm/build/libs")
    val mainJar = jarEntries(File(libsDir, "jvm_3.jar"))
    mainJar should contain("shared/Shared.class")
    mainJar should contain("shared/Only3.class")
    mainJar should contain("shared.txt")

    val sourcesJar = jarEntries(File(libsDir, "jvm_3-sources.jar"))
    sourcesJar should contain("shared/Shared.scala")
    sourcesJar should contain("shared/Only3.scala")
    sourcesJar should contain("shared.txt")

    val testSourcesJar = jarEntries(File(libsDir, "jvm_3-test-sources.jar"))
    testSourcesJar should contain("shared/SharedTest.scala")
    testSourcesJar should contain("shared-test.txt")

  it should "compile a backend whose sources are only shared, and rebuild when only a shared file changes" in:
    val daemonJvmArguments = Seq("-Didea.active=true", "-Dorg.podval.tools.test.daemon=intellij-shared-sources")
    val project = TestProject(Seq("intellij-shared-sources", "idea-shared-only"), daemonJvmArguments)
    val writer = project.writer(None)
    writer.writeSettings(Seq(
      Fragments.settingsManagement,
      Fragments.rootProjectName("idea-shared-only"),
      Fragments.includeScalaJsPluginBuild,
      Fragments.includeSubprojects(Seq("jvm", "shared"))
    ))
    writer.writeBuild(Seq(
      Fragments.applyScalaJsPlugin,
      Fragments.scalaVersion(scala3)
    ))
    Files.write(File(project.projectDir, "jvm/build.gradle"), "")
    Files.write(File(project.projectDir, "shared/build.gradle"), "")
    Files.write(
      File(project.projectDir, "shared/src/main/scala/shared/Shared.scala"),
      """package shared
        |object Shared:
        |  def marker: Int = 1
        |""".stripMargin
    )
    val first = project.build(":jvm:compileScala")
    first should not include "> Task :jvm:compileScala NO-SOURCE"
    compiled(project, "shared/Shared.class") shouldBe true

    Files.write(
      File(project.projectDir, "shared/src/main/scala/shared/Shared.scala"),
      """package shared
        |object Shared:
        |  def marker: Int = 2
        |""".stripMargin
    )
    val second = project.build(":jvm:compileScala")
    second should not include "> Task :jvm:compileScala UP-TO-DATE"
    compiled(project, "shared/Shared.class") shouldBe true

  it should "attach child-version shared sources when the parent has no matching version-specific root" in:
    val daemonJvmArguments = Seq("-Didea.active=true", "-Dorg.podval.tools.test.daemon=intellij-shared-sources")
    val project = TestProject(Seq("intellij-shared-sources", "idea-child-version"), daemonJvmArguments)
    val writer = project.writer(None)
    writer.writeSettings(Seq(
      Fragments.settingsManagement,
      Fragments.rootProjectName("idea-child-version"),
      Fragments.includeScalaJsPluginBuild,
      Fragments.includeSubprojects(Seq("jvm", "shared"))
    ))
    writer.writeBuild(Seq(
      Fragments.applyScalaJsPlugin,
      Fragments.scalaVersion(scala3)
    ))
    Files.write(File(project.projectDir, "jvm/build.gradle"), s"scala.scalaVersion = '$scala213'\n")
    Files.write(File(project.projectDir, "shared/build.gradle"), "")
    Files.write(
      File(project.projectDir, "shared/src/main/scala/shared/Shared.scala"),
      """package shared
        |object Shared {
        |  def marker: Int = 1
        |}
        |""".stripMargin
    )
    // No shared/src/main/scala-3 directory: only scala-2.13 exists next to plain scala.
    Files.write(
      File(project.projectDir, "shared/src/main/scala-2.13/shared/Only213.scala"),
      """package shared
        |object Only213 {
        |  def marker: Int = 213
        |}
        |""".stripMargin
    )
    Files.write(
      File(project.projectDir, "jvm/src/main/scala/jvm/Use213.scala"),
      """package jvm
        |object Use213 {
        |  def total: Int = shared.Shared.marker + shared.Only213.marker
        |}
        |""".stripMargin
    )
    deleteRecursively(File(project.projectDir, "jvm/build"))
    deleteRecursively(File(project.projectDir, ".gradle/configuration-cache"))

    val output = project.build(":jvm:compileScala")
    output should cacheStored
    compiled(project, "shared/Shared.class") shouldBe true
    compiled(project, "shared/Only213.class") shouldBe true
    compiled(project, "jvm/Use213.class") shouldBe true

  private def mixedProject(
    caseName: String,
    ideaActive: Boolean,
    extraSharedSrcDir: Boolean
  ): TestProject =
    val daemonJvmArguments: Seq[String] =
      if ideaActive then Seq("-Didea.active=true", "-Dorg.podval.tools.test.daemon=intellij-shared-sources")
      else Seq.empty
    val testProject: TestProject = TestProject(Seq("intellij-shared-sources", caseName), daemonJvmArguments)
    val writer = testProject.writer(None)
    writer.writeSettings(Seq(
      Fragments.settingsManagement,
      Fragments.rootProjectName(caseName),
      Fragments.includeScalaJsPluginBuild,
      Fragments.includeSubprojects(Seq("jvm", "shared"))
    ))
    writer.writeBuild(Seq(
      Fragments.applyScalaJsPlugin,
      Fragments.scalaVersion(scala3),
      reportScript
    ))
    Files.write(File(testProject.projectDir, "jvm/build.gradle"), "")
    Files.write(
      File(testProject.projectDir, "shared/build.gradle"),
      if extraSharedSrcDir then "sourceSets.main.scala.srcDir 'src/main/common'\n" else ""
    )
    Files.write(
      File(testProject.projectDir, "shared/src/main/scala/shared/Shared.scala"),
      """package shared
        |
        |object Shared:
        |  def marker: Int = 1
        |""".stripMargin
    )
    Files.write(
      File(testProject.projectDir, "shared/src/main/scala-3/shared/Only3.scala"),
      """package shared
        |
        |object Only3:
        |  def marker: Int = 3
        |""".stripMargin
    )
    Files.write(File(testProject.projectDir, "shared/src/main/resources/shared.txt"), "shared\n")
    Files.write(File(testProject.projectDir, "jvm/src/main/resources/jvm.txt"), "jvm\n")
    Files.write(
      File(testProject.projectDir, "shared/src/test/scala/shared/SharedTest.scala"),
      """package shared
        |
        |object SharedTest:
        |  def marker: Int = 11
        |""".stripMargin
    )
    Files.write(
      File(testProject.projectDir, "jvm/src/test/scala/jvm/UseTest.scala"),
      """package jvm
        |
        |object UseTest:
        |  def marker: Int = shared.SharedTest.marker
        |""".stripMargin
    )
    if extraSharedSrcDir then
      Files.write(
        File(testProject.projectDir, "shared/src/main/common/shared/Extra.scala"),
        """package shared
          |
          |object Extra:
          |  def marker: Int = 7
          |""".stripMargin
      )
    writeUse(testProject, extraSharedSrcDir, marker = 1)
    deleteRecursively(File(testProject.projectDir, "jvm/build"))
    deleteRecursively(File(testProject.projectDir, ".gradle/configuration-cache"))
    testProject

  private def deleteRecursively(file: File): Unit =
    Option(file.listFiles).foreach(_.foreach(deleteRecursively))
    file.delete()

  private def writeUse(project: TestProject, extra: Boolean, marker: Int): Unit =
    val extraTerm: String = if extra then " + shared.Extra.marker" else ""
    Files.write(
      File(project.projectDir, "jvm/src/main/scala/jvm/Use.scala"),
      s"""package jvm
         |
         |object Use:
         |  def marker: Int = $marker
         |  def total: Int = shared.Shared.marker + shared.Only3.marker$extraTerm
         |""".stripMargin
    )

  private def reportScript: String =
    """def sourcePaths(dirs) {
      |  dirs.collect { it.absolutePath }.sort().join(',')
      |}
      |
      |gradle.projectsEvaluated {
      |  println 'CONFIG_SCALA ' + sourcePaths(project(':jvm').sourceSets.main.scala.srcDirs)
      |  println 'CONFIG_RESOURCES ' + sourcePaths(project(':jvm').sourceSets.main.resources.srcDirs)
      |  println 'CONFIG_TEST_SCALA ' + sourcePaths(project(':jvm').sourceSets.test.scala.srcDirs)
      |}
      |
      |tasks.register('report') {
      |  dependsOn ':jvm:compileScala', ':jvm:processResources', ':jvm:compileTestScala'
      |}
      |""".stripMargin

  private def hasDir(output: String, prefix: String, suffix: String): Boolean =
    output.linesIterator
      .find(_.startsWith(s"$prefix "))
      .toSeq
      .flatMap(_.drop(prefix.length + 1).split(",").toSeq)
      .exists(_.replace('\\', '/').endsWith(suffix))

  private def compiled(project: TestProject, classFile: String): Boolean =
    File(project.projectDir, s"jvm/build/classes/scala/main/$classFile").isFile

  private def compiledTest(project: TestProject, classFile: String): Boolean =
    File(project.projectDir, s"jvm/build/classes/scala/test/$classFile").isFile

  private def resourceCopied(project: TestProject): Boolean =
    File(project.projectDir, "jvm/build/resources/main/shared.txt").isFile

  private def jarEntries(jar: File): Set[String] =
    val zip = ZipFile(jar)
    try zip.entries().asScala.map(_.getName).toSet
    finally zip.close()

  private def cacheStored =
    include("Configuration cache entry stored") or include("Reusing configuration cache")
