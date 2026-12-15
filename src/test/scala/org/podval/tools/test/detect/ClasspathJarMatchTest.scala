package org.podval.tools.test.detect

import org.scalatest.flatspec.AnyFlatSpec
import org.scalatest.matchers.should.Matchers

class ClasspathJarMatchTest extends AnyFlatSpec, Matchers:
  "a library jar path" should "match the artifact name" in:
    val path: String =
      "/caches/modules-2/files-2.1/org.scala-lang/scala-library/2.13.18/abc/scala-library-2.13.18.jar"
    SbtTestFramework.matchesArtifact(path, "scala-library") shouldBe true

  "the plugin jar" should "match its file name" in:
    SbtTestFramework.matchesArtifact(
      "/build/libs/org.podval.tools.scalajs-2.5.0.jar",
      "org.podval.tools.scalajs"
    ) shouldBe true

  "a longer artifact name" should "not match a shorter token" in:
    SbtTestFramework.matchesArtifact(
      "/caches/scala-library-extra-1.0.jar",
      "scala-library"
    ) shouldBe false
    SbtTestFramework.matchesArtifact(
      "/caches/my-scala-library-2.13.18.jar",
      "scala-library"
    ) shouldBe false

  "a jar URL" should "match the entry file name" in:
    SbtTestFramework.matchesArtifact(
      "file:/repo/scala-library-2.12.21.jar!/scala/App.class",
      "scala-library"
    ) shouldBe true
