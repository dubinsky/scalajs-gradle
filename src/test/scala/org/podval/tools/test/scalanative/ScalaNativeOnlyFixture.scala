package org.podval.tools.test.scalanative

import org.podval.tools.test.testproject.ForClass.*
import org.podval.tools.test.testproject.{Feature, Fixture, ForClass, SourceFile}

object ScalaNativeOnlyFixture extends Fixture(
  framework = org.podval.tools.test.framework.MUnit,
  mainSources = Seq(
    SourceFile(name = "NativeApp", content =
      s"""object NativeApp {
         |  def greeting(name: String): String = s"Hello, $$name!"
         |  def main(args: Array[String]): Unit = println(greeting("Scala Native"))
         |}
         |""".stripMargin
    )
  ),
  runOutputExpectations = Seq(
    "Hello, Scala Native!"
  ),
  testSources = Seq(
    SourceFile(name = "NativeAppTest", content =
      s"""class NativeAppTest extends munit.FunSuite {
         |  test("greeting") { assertEquals(NativeApp.greeting("World"), "Hello, World!") }
         |  test("greeting failure") { assertEquals(NativeApp.greeting("World"), "Hello, World") }
         |}
         |""".stripMargin
    )
  )
):
  override def checks(feature: Feature): Seq[ForClass] = Seq(
    forClass("NativeAppTest",
      passed("greeting"),
      failed("greeting failure"),

      testCount(2),
      failedCount(1)
    )
  )
