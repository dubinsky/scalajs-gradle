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

  "a shared scala-3 directory" should "compile into the backend" in:
    val project = mixed("scala-3-root")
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
        |  def marker: Int = shared.Only3.marker
        |""".stripMargin
    )
    project.build(":jvm:compileScala")
    File(project.projectDir, "jvm/build/classes/scala/main/shared/Only3.class").isFile shouldBe true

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

  "a backend afterEvaluate Scala version" should "select JS and Native dependencies for that version" in:
    Seq(
      ("js", "_sjs1_2.13", "_sjs1_3:"),
      ("native", "_native0.5_2.13", "_native0.5_3:")
    ).foreach: (backend, expected, unexpected) =>
      val project = mixedBackend(s"$backend-after-evaluate", backend)
      Files.write(
        File(project.projectDir, s"$backend/build.gradle"),
        s"""afterEvaluate {
           |  scala.scalaVersion = '$scala213'
           |}
           |tasks.register('report') {
           |  def names = configurations.runtimeClasspath.incoming.artifacts.artifacts.collect {
           |    it.id.componentIdentifier.displayName
           |  }.sort().join(' ')
           |  doLast { println 'ARTIFACTS ' + names }
           |}
           |""".stripMargin
      )
      Files.write(
        File(project.projectDir, s"$backend/src/main/scala/example/Main.scala"),
        """package example
          |object Main
          |""".stripMargin
      )
      val output = project.build(s":$backend:report")
      output should include(expected)
      output should not include unexpected

  it should "fail on JS and Native when the Scala version changes after backend dependencies were selected" in:
    Seq("js", "native").foreach: backend =>
      val project = mixedBackend(s"$backend-after-evaluate-late", backend)
      Files.write(
        File(project.projectDir, s"$backend/build.gradle"),
        s"""afterEvaluate {
           |  configurations.runtimeClasspath.resolve()
           |  scala.scalaVersion = '$scala213'
           |}
           |""".stripMargin
      )
      project.buildAndFail(s":$backend:jar") should include("does not match scala.scalaVersion")

  "an explicit backend library" should "stay the only declaration after an early resolve" in:
    Seq(
      ("js", "org.scala-js:scalajs-library_2.13:1.22.0", "scalajs-library", "1.22.0", "1.23.0"),
      ("native", "org.scala-native:scalalib_native0.5_2.13:2.13.18+0.5.13", "scalalib", "0.5.13", "0.5.14")
    ).foreach: (backend, dependency, artifact, explicit, default) =>
      val project = mixedBackend(s"$backend-explicit-library", backend)
      Files.write(
        File(project.projectDir, s"$backend/build.gradle"),
        s"""scala.scalaVersion = '$scala213'
           |dependencies {
           |  implementation '$dependency'
           |}
           |afterEvaluate {
           |  configurations.runtimeClasspath.resolve()
           |}
           |tasks.register('report') {
           |  def versions = configurations.implementation.allDependencies.findAll {
           |    it.name.startsWith('$artifact')
           |  }.collect { it.version }.sort().join(',')
           |  doLast { println 'VERSIONS ' + versions }
           |}
           |""".stripMargin
      )
      val output = project.build(s":$backend:report")
      output should include("VERSIONS ")
      output should include(explicit)
      output should not include default

  "a same-named library from another group" should "not count as an explicit backend library" in:
    val project = mixedBackend("js-other-group", "js")
    Files.write(
      File(project.projectDir, "js/build.gradle"),
      s"""scala.scalaVersion = '$scala213'
         |dependencies {
         |  implementation 'com.example:scalajs-library_2.13:1.22.0'
         |}
         |tasks.register('report') {
         |  def names = configurations.implementation.allDependencies.collect { it.group + ':' + it.name }.sort().join(' ')
         |  doLast { println 'MODULES ' + names }
         |}
         |""".stripMargin
    )
    val output = project.build(":js:report")
    output should include("com.example:scalajs-library_2.13")
    output should include("org.scala-js:scalajs-library_2.13")

  "junit4 on Scala 2" should "add the compiler plugin after an early resolve" in:
    Seq("js", "native").foreach: backend =>
      val project = mixedBackend(s"$backend-junit4-resolve", backend)
      Files.write(
        File(project.projectDir, s"$backend/build.gradle"),
        s"""scala.scalaVersion = '$scala213'
           |dependencies {
           |  testImplementation scalaBackend.junit4()
           |}
           |afterEvaluate {
           |  configurations.runtimeClasspath.resolve()
           |}
           |tasks.register('report') {
           |  def names = configurations.testScalaCompilerPlugins.allDependencies.collect { it.name }.sort().join(',')
           |  doLast { println 'PLUGINS ' + names }
           |}
           |""".stripMargin
      )
      val output = project.build(s":$backend:report")
      val plugins = output.linesIterator.find(_.startsWith("PLUGINS ")).get.stripPrefix("PLUGINS ").trim
      plugins should not be empty

  "backend configuration" should "run once on JS and Native" in:
    Seq("js", "native").foreach: backend =>
      val project = mixedBackend(s"once-$backend", backend)
      Files.write(
        File(project.projectDir, s"$backend/build.gradle"),
        s"""scala.scalaVersion = '$scala213'
           |tasks.register('report') {
           |  def compile = tasks.named('compileTestScala').get()
           |  def files = compile.scalaCompilerPlugins.files.collect { it.name }
           |  doLast {
           |    println 'PLUGIN_FILES ' + files.size()
           |    println 'PLUGIN_UNIQUE ' + files.unique().size()
           |  }
           |}
           |""".stripMargin
      )
      val output = project.build(s":$backend:report")
      val files = output.linesIterator.find(_.startsWith("PLUGIN_FILES ")).get.stripPrefix("PLUGIN_FILES ").trim.toInt
      val unique = output.linesIterator.find(_.startsWith("PLUGIN_UNIQUE ")).get.stripPrefix("PLUGIN_UNIQUE ").trim.toInt
      files shouldBe unique
      files should be > 0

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

  private def mixedBackend(caseName: String, backend: String): TestProject =
    val project = TestProject(Seq("mixed-lifecycle", caseName))
    val writer = project.writer(None)
    writer.writeSettings(Seq(
      Fragments.settingsManagement,
      Fragments.rootProjectName(caseName),
      Fragments.includeScalaJsPluginBuild,
      Fragments.includeSubprojects(Seq(backend, "shared"))
    ))
    writer.writeBuild(Seq(
      Fragments.applyScalaJsPlugin,
      Fragments.scalaVersion(scala3)
    ))
    Files.write(File(project.projectDir, s"$backend/build.gradle"), "")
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
