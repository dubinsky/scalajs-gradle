package org.podval.tools.scalanative

import org.scalatest.flatspec.AnyFlatSpec
import org.scalatest.matchers.should.Matchers
import java.io.File

class ScalaNativeToolchainTest extends AnyFlatSpec, Matchers:
  "target options" should "collect --target= and -target pairs" in:
    ScalaNativeToolchain.targetOptions(Seq("--target=aarch64-unknown-linux-gnu", "-O2")) shouldBe
      Seq("--target=aarch64-unknown-linux-gnu")
    ScalaNativeToolchain.targetOptions(Seq("-target", "aarch64-unknown-linux-gnu")) shouldBe
      Seq("-target", "aarch64-unknown-linux-gnu")

  it should "ignore -target= values" in:
    ScalaNativeToolchain.targetOptions(Seq("-target=aarch64-unknown-linux-gnu")) shouldBe Seq.empty[String]

  it should "trim elements the way Scala Native does" in:
    ScalaNativeToolchain.targetOptions(Seq(" -target", " aarch64-unknown-linux-gnu ")) shouldBe
      Seq("-target", "aarch64-unknown-linux-gnu")

  "discover" should "find clang and clang++" in:
    val clang: File = ScalaNativeToolchain.discover("clang")
    val clangpp: File = ScalaNativeToolchain.discover("clang++")
    clang.isFile shouldBe true
    clangpp.isFile shouldBe true
    clang.getName should (equal("clang") or equal("clang.exe"))
    clangpp.getName should (equal("clang++") or equal("clang++.exe"))

  "probe" should "read the compiler version and default target" in:
    val clang: File = ScalaNativeToolchain.discover("clang")
    val probe: ScalaNativeToolchain.Probe = ScalaNativeToolchain.probe(clang, Seq.empty)
    probe.version should not be empty
    probe.triple should not be empty
    probe.triple should include("-")

  it should "report the target selected by compile options" in:
    val clang: File = ScalaNativeToolchain.discover("clang")
    val options: Seq[String] = ScalaNativeToolchain.targetOptions(Seq("--target=aarch64-unknown-linux-gnu"))
    val probe: ScalaNativeToolchain.Probe = ScalaNativeToolchain.probe(clang, options)
    probe.triple shouldBe "aarch64-unknown-linux-gnu"

  it should "read clang++ version" in:
    val clangpp: File = ScalaNativeToolchain.discover("clang++")
    val probe: ScalaNativeToolchain.Probe = ScalaNativeToolchain.probe(clangpp, Seq.empty)
    probe.version should not be empty
