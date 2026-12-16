package org.podval.tools.node

import org.scalatest.flatspec.AnyFlatSpec
import org.scalatest.matchers.should.Matchers

class NodeSetupStampTest extends AnyFlatSpec, Matchers:
  private val hash: String = "abc"

  "lines" should "sort module specs" in:
    NodeSetupStamp.lines("20.0.0", List("b", "a"), hash) shouldBe
      NodeSetupStamp.lines("20.0.0", List("a", "b"), hash)

  it should "change when the Node version, a module, or package.json changes" in:
    val base: Seq[String] = NodeSetupStamp.lines("20.0.0", List("jsdom"), hash)
    NodeSetupStamp.lines("20.0.1", List("jsdom"), hash) should !==(base)
    NodeSetupStamp.lines("20.0.0", List("jsdom", "source-map-support"), hash) should !==(base)
    NodeSetupStamp.lines("20.0.0", List("jsdom"), "def") should !==(base)

  "matches" should "require the install files and the same lines" in:
    val lines: Seq[String] = NodeSetupStamp.lines("20.0.0", List("jsdom"), hash)
    NodeSetupStamp.matches(lines, lines, packageJsonExists = true, nodeModulesExists = true) shouldBe true
    NodeSetupStamp.matches(lines, lines, packageJsonExists = false, nodeModulesExists = true) shouldBe false
    NodeSetupStamp.matches(lines, lines, packageJsonExists = true, nodeModulesExists = false) shouldBe false
    NodeSetupStamp.matches(Seq("node 20.0.0"), lines, packageJsonExists = true, nodeModulesExists = true) shouldBe false

  "sha256" should "hash the empty file and a known payload" in:
    NodeSetupStamp.sha256(Array.emptyByteArray) shouldBe
      "e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855"
    NodeSetupStamp.sha256("abc".getBytes("UTF-8")) shouldBe
      "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad"
