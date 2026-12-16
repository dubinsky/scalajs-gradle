package org.podval.tools.node

import org.scalatest.flatspec.AnyFlatSpec
import org.scalatest.matchers.should.Matchers

class NodeProjectInstallTest extends AnyFlatSpec, Matchers:
  private def prod(modules: String*): List[String] =
    List("install", "--save-prod", "--save-exact", "--include=dev") ++ modules

  private def dev(modules: String*): List[String] =
    List("install", "--save-dev", "--save-exact", "--include=dev") ++ modules

  "installCommands" should "install from package.json without pruning devDependencies when both lists are empty" in:
    NodeProject.installCommands(Nil, Nil) shouldBe List(prod())

  it should "save production specs after development specs" in:
    NodeProject.installCommands(List("jsdom@26.1.0"), List("source-map-support")) shouldBe List(
      dev("source-map-support"),
      prod("jsdom@26.1.0")
    )

  it should "skip the production command when only devModules is set" in:
    NodeProject.installCommands(Nil, List("jsdom@26.1.0")) shouldBe List(dev("jsdom@26.1.0"))

  it should "skip the development command when only modules is set" in:
    NodeProject.installCommands(List("jsdom@26.1.0"), Nil) shouldBe List(prod("jsdom@26.1.0"))
