package org.podval.tools.build

import org.podval.tools.test.testproject.{Fragments, TestProject}
import org.podval.tools.util.Files
import org.scalatest.flatspec.AnyFlatSpec
import org.scalatest.matchers.should.Matchers
import java.io.File
import java.util.zip.ZipFile
import scala.jdk.CollectionConverters.EnumerationHasAsScala

class ScalaVersionProjectsTest extends AnyFlatSpec, Matchers:
  private val version: String = "1.2.3"
  private val scala3: ScalaVersion.Known = ScalaBinaryVersion.Scala3WithScala3Library.scalaVersionDefault
  private val scala213: ScalaVersion.Known = ScalaBinaryVersion.Scala2_13.scalaVersionDefault

  "two Scala versions" should "build once and aggregate into one bundle" in :
    val project: TestProject = TestProject(Seq("scala-versions", "bundle"))
    val root: File = project.projectDir
    Files.write(File(root, "settings.gradle"), settings)
    Files.write(File(root, "v3/build.gradle"), subproject(scala3, dependOnV213 = true))
    Files.write(File(root, "v213/build.gradle"), subproject(scala213, dependOnV213 = false))
    writeSources(root)

    project.build(
      ":v3:compileScala",
      ":v213:compileScala",
      ":v3:generatePomFileForLibraryPublication",
      ":v213:generatePomFileForLibraryPublication",
      ":v3:generateMetadataFileForLibraryPublication",
      ":v213:generateMetadataFileForLibraryPublication",
      "nmcpZipAggregation"
    )

    File(root, s"v3/build/libs/mylib_3-$version.jar").isFile shouldBe true
    File(root, s"v213/build/libs/mylib_2.13-$version.jar").isFile shouldBe true

    val pom3: String = read(root, "v3/build/publications/library/pom-default.xml")
    val pom213: String = read(root, "v213/build/publications/library/pom-default.xml")
    pom3 should include("<artifactId>mylib_3</artifactId>")
    pom3 should include("<artifactId>mylib_2.13</artifactId>")
    pom213 should include("<artifactId>mylib_2.13</artifactId>")
    read(root, "v3/build/publications/library/module.json") should include(""""module": "mylib_3"""")
    read(root, "v213/build/publications/library/module.json") should include(""""module": "mylib_2.13"""")

    val zipFile: File = File(root, "build/nmcp/zip/aggregation.zip")
    zipFile.isFile shouldBe true
    val zip = new ZipFile(zipFile)
    try
      val names: Seq[String] = zip.entries.asScala.map(_.getName).toSeq
      val pom3Name: String = entry(names, s"mylib_3-$version.pom")
      val module3Name: String = entry(names, s"mylib_3-$version.module")
      val jar3Name: String = entry(names, s"mylib_3-$version.jar")
      val pom213Name: String = entry(names, s"mylib_2.13-$version.pom")
      val module213Name: String = entry(names, s"mylib_2.13-$version.module")
      entry(names, s"mylib_2.13-$version.jar")
      readZip(zip, pom3Name) should include("<artifactId>mylib_3</artifactId>")
      readZip(zip, module3Name) should include(""""module": "mylib_3"""")
      readZip(zip, pom213Name) should include("<artifactId>mylib_2.13</artifactId>")
      readZip(zip, module213Name) should include(""""module": "mylib_2.13"""")
      val listed: String = names.mkString("\n")
      listed should not include "v3_3"
      listed should not include "v213_2.13"
      jar3Name.nonEmpty shouldBe true
    finally zip.close()

  private def entry(names: Seq[String], suffix: String): String =
    names.find(_.endsWith(suffix)).getOrElse(fail(s"missing $suffix in ${names.mkString(", ")}"))

  private def readZip(zip: ZipFile, name: String): String =
    val source = scala.io.Source.fromInputStream(zip.getInputStream(zip.getEntry(name)))
    try source.mkString finally source.close()

  private def read(root: File, path: String): String =
    Files.read(File(root, path)).mkString("\n")

  private def settings: String =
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
       |  id 'com.gradleup.nmcp.settings' version '1.6.2'
       |}
       |
       |dependencyResolutionManagement {
       |  repositories {
       |    mavenCentral()
       |  }
       |}
       |
       |nmcpSettings {
       |  centralPortal {
       |    username = 'user'
       |    password = 'password'
       |    publishingType = 'USER_MANAGED'
       |  }
       |}
       |
       |include 'v3'
       |include 'v213'
       |${Fragments.rootProjectName("cross-scala")}
       |""".stripMargin

  private def subproject(scalaVersion: ScalaVersion, dependOnV213: Boolean): String =
    val dependency: String =
      if !dependOnV213 then ""
      else
        """dependencies {
          |  implementation project(':v213')
          |}
          |""".stripMargin
    s"""plugins {
       |  id 'org.podval.tools.scala' version '0.0.0'
       |  id 'maven-publish'
       |}
       |${Fragments.scalaVersion(scalaVersion)}
       |group = 'org.example'
       |version = '$version'
       |base.archivesName = 'mylib'
       |sourceSets.main.scala.srcDir '../shared/src/main/scala'
       |$dependency
       |publishing {
       |  publications {
       |    library(MavenPublication) {
       |      from components.java
       |    }
       |  }
       |}
       |""".stripMargin

  private def writeSources(root: File): Unit =
    Files.write(
      File(root, "shared/src/main/scala/lib/Shared.scala"),
      """package lib
        |
        |object Shared {
        |  def marker: Int = 1
        |}
        |""".stripMargin
    )
    Files.write(
      File(root, "shared/src/main/scala-3/lib/Only3.scala"),
      """package lib
        |
        |object Only3 {
        |  inline def marker: Int = 3
        |}
        |""".stripMargin
    )
    Files.write(
      File(root, "shared/src/main/scala-2.13/lib/Only213.scala"),
      """package lib
        |
        |object Only213 {
        |  def marker: Int = 213
        |}
        |""".stripMargin
    )
    Files.write(
      File(root, "v3/src/main/scala/lib/Use.scala"),
      """package lib
        |
        |object Use {
        |  def total: Int = Shared.marker + Only213.marker + Only3.marker
        |}
        |""".stripMargin
    )
    Files.write(
      File(root, "v213/src/main/scala/lib/Use.scala"),
      """package lib
        |
        |object Use {
        |  def total: Int = Shared.marker + Only213.marker
        |}
        |""".stripMargin
    )
