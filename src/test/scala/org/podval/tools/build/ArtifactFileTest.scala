package org.podval.tools.build

import org.scalatest.flatspec.AnyFlatSpec
import org.scalatest.matchers.should.Matchers
import java.io.File

class ArtifactFileTest extends AnyFlatSpec, Matchers:
  private def parsed(fileName: String): Artifact = Artifact.fromFile(File(fileName))

  "a release jar" should "split the artifact name from the version" in:
    val artifact: Artifact = parsed("scala-library-2.13.18.jar")
    artifact.name shouldBe "scala-library"
    artifact.version shouldBe Some("2.13.18")
    artifact.scalaVersion shouldBe None
    artifact.backend shouldBe None
    artifact.extension shouldBe Some("jar")

  "a Scala 3 library jar" should "keep the binary suffix out of the version" in:
    val artifact: Artifact = parsed("scala3-library_3-3.10.1.jar")
    artifact.name shouldBe "scala3-library"
    artifact.scalaVersion shouldBe Some("3")
    artifact.backend shouldBe None
    artifact.version shouldBe Some("3.10.1")

  "a Scala.js jar" should "keep the backend and Scala suffixes" in:
    val artifact: Artifact = parsed("scalajs-library_sjs1_2.13-1.23.0.jar")
    artifact.name shouldBe "scalajs-library"
    artifact.backend shouldBe Some("sjs1")
    artifact.scalaVersion shouldBe Some("2.13")
    artifact.version shouldBe Some("1.23.0")

  "a Scala Native jar" should "keep a dotted backend suffix" in:
    val artifact: Artifact = parsed("nativelib_native0.5_3-0.5.13.jar")
    artifact.name shouldBe "nativelib"
    artifact.backend shouldBe Some("native0.5")
    artifact.scalaVersion shouldBe Some("3")
    artifact.version shouldBe Some("0.5.13")

  "a prerelease" should "stay in the version" in:
    val scala3: Artifact = parsed("scala3-library_3-3.8.0-RC1.jar")
    scala3.name shouldBe "scala3-library"
    scala3.scalaVersion shouldBe Some("3")
    scala3.version shouldBe Some("3.8.0-RC1")

    val milestone: Artifact = parsed("scala-library-2.13.0-M3.jar")
    milestone.name shouldBe "scala-library"
    milestone.version shouldBe Some("2.13.0-M3")

    val snapshot: Artifact = parsed("scala-library-2.13.18-SNAPSHOT.jar")
    snapshot.name shouldBe "scala-library"
    snapshot.version shouldBe Some("2.13.18-SNAPSHOT")

  "a sources jar" should "not be read as the library version" in:
    val artifact: Artifact = parsed("scala-library-2.13.18-sources.jar")
    artifact.name shouldBe "scala-library-2.13.18"
    artifact.version shouldBe Some("sources")
