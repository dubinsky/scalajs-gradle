package org.podval.tools.scalajs

import org.gradle.api.tasks.testing.TestFailure
import org.podval.tools.util.Files
import org.scalatest.flatspec.AnyFlatSpec
import org.scalatest.matchers.should.Matchers
import java.io.File
import java.nio.file.Files as JFiles

class ClosureCompilerSourceMapperTest extends AnyFlatSpec, Matchers:
  "sourceMapFile" should "resolve a relative map name next to the entry" in:
    withEntry("//# sourceMappingURL=main.js.map"): entry =>
      val result: Option[File] = ClosureCompilerSourceMapper.sourceMapFile(entry)
      result.map(_.getCanonicalPath) shouldBe Some(new File(entry.getParentFile, "main.js.map").getCanonicalPath)
      result.get.exists shouldBe false

  it should "resolve a ./ relative map name to the same file" in:
    withEntry("//# sourceMappingURL=./main.js.map"): entry =>
      ClosureCompilerSourceMapper.sourceMapFile(entry).map(_.getCanonicalPath) shouldBe
        Some(new File(entry.getParentFile, "main.js.map").getCanonicalPath)

  it should "return None when the entry has no source map comment" in:
    withEntry("var x = 1;"): entry =>
      ClosureCompilerSourceMapper.sourceMapFile(entry) shouldBe None

  it should "ignore a sourceMappingURL marker that is not its own comment line" in:
    withEntry("var x = \"//# sourceMappingURL=nope.js.map\";"): entry =>
      ClosureCompilerSourceMapper.sourceMapFile(entry) shouldBe None

  it should "ignore an empty sourceMappingURL" in:
    withEntry("//# sourceMappingURL="): entry =>
      ClosureCompilerSourceMapper.sourceMapFile(entry) shouldBe None

  it should "trim trailing whitespace on a sourceMappingURL" in:
    withEntry("//# sourceMappingURL=main.js.map  "): entry =>
      ClosureCompilerSourceMapper.sourceMapFile(entry).map(_.getCanonicalPath) shouldBe
        Some(new File(entry.getParentFile, "main.js.map").getCanonicalPath)

  it should "return None for a non-file URL and for a scheme-relative URL" in:
    withEntry("//# sourceMappingURL=https://example.com/main.js.map"): entry =>
      ClosureCompilerSourceMapper.sourceMapFile(entry) shouldBe None
    withEntry("//# sourceMappingURL=//host/map"): entry =>
      ClosureCompilerSourceMapper.sourceMapFile(entry) shouldBe None

  it should "return None for an illegal URI" in:
    withEntry("//# sourceMappingURL=not a uri"): entry =>
      ClosureCompilerSourceMapper.sourceMapFile(entry) shouldBe None

  it should "use the last sourceMappingURL comment" in:
    withEntry(
      "//# sourceMappingURL=main.js.map",
      "//# sourceMappingURL=other.js.map"
    ): entry =>
      ClosureCompilerSourceMapper.sourceMapFile(entry).map(_.getCanonicalPath) shouldBe
        Some(new File(entry.getParentFile, "other.js.map").getCanonicalPath)

  it should "accept an authority-less file URI" in:
    val directory: File = JFiles.createTempDirectory("closure-compiler-source-mapper").toFile
    try
      val mapFile: File = new File(directory, "abs.map")
      Files.write(mapFile, "map")
      val entry: File = new File(directory, "main.js")
      Files.write(entry, s"//# sourceMappingURL=${mapFile.toURI.toASCIIString}")
      ClosureCompilerSourceMapper.sourceMapFile(entry).map(_.getCanonicalPath) shouldBe
        Some(mapFile.getCanonicalPath)
    finally deleteDirectory(directory)

  it should "fail when the entry file is missing" in:
    val directory: File = JFiles.createTempDirectory("closure-compiler-source-mapper").toFile
    try
      val caught: Throwable = intercept[Throwable]:
        ClosureCompilerSourceMapper.sourceMapFile(new File(directory, "missing.js"))
      caught should not be a[IllegalArgumentException]
    finally deleteDirectory(directory)

  it should "return None for a query or a fragment" in:
    withEntry("//# sourceMappingURL=main.js.map?v=1"): entry =>
      ClosureCompilerSourceMapper.sourceMapFile(entry) shouldBe None
    withEntry("//# sourceMappingURL=main.js.map#x"): entry =>
      ClosureCompilerSourceMapper.sourceMapFile(entry) shouldBe None

  it should "not fall back to an earlier comment when the last comment is not a local file" in:
    withEntry(
      "//# sourceMappingURL=main.js.map",
      "//# sourceMappingURL=https://example.com/x.map"
    ): entry =>
      ClosureCompilerSourceMapper.sourceMapFile(entry) shouldBe None

  "sourceMap" should "handle a missing map file and preserve assertion vs non-assertion failure details" in:
    val directory: File = JFiles.createTempDirectory("closure-compiler-source-mapper").toFile
    try
      val mapper = ClosureCompilerSourceMapper(new File(directory, "missing.js.map"))

      val nonAssertion: TestFailure =
        mapper.sourceMap(TestFailure.fromTestFrameworkFailure(new RuntimeException("boom")))
      nonAssertion.getDetails.isAssertionFailure shouldBe false
      nonAssertion.getDetails.getMessage shouldBe "boom"

      val assertion: TestFailure =
        mapper.sourceMap(TestFailure.fromTestAssertionFailure(new AssertionError("diff"), "expected", "actual"))
      assertion.getDetails.isAssertionFailure shouldBe true
      assertion.getDetails.getExpected shouldBe "expected"
      assertion.getDetails.getActual shouldBe "actual"
    finally deleteDirectory(directory)

  it should "leave the test failure unmapped when the source map cannot be parsed" in:
    val directory: File = JFiles.createTempDirectory("closure-compiler-source-mapper").toFile
    try
      val mapFile: File = new File(directory, "broken.js.map")
      Files.write(mapFile, "not a source map")
      val mapper = ClosureCompilerSourceMapper(mapFile)
      val failure: TestFailure = mapper.sourceMap(TestFailure.fromTestFrameworkFailure(new RuntimeException("boom")))
      failure.getDetails.getMessage shouldBe "boom"
    finally deleteDirectory(directory)

  private def withEntry(lines: String*)(body: File => Unit): Unit =
    val directory: File = JFiles.createTempDirectory("closure-compiler-source-mapper").toFile
    try
      val entry: File = new File(directory, "main.js")
      Files.write(entry, lines)
      body(entry)
    finally deleteDirectory(directory)

  private def deleteDirectory(directory: File): Unit =
    Option(directory.listFiles).foreach(_.foreach(_.delete()))
    directory.delete()
