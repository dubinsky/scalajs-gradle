package org.podval.tools.scalanative

import org.scalatest.flatspec.AnyFlatSpec
import org.scalatest.matchers.should.Matchers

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
