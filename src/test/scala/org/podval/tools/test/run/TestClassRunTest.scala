package org.podval.tools.test.run

import org.podval.tools.build.TestFramework
import org.scalatest.flatspec.AnyFlatSpec
import org.scalatest.matchers.should.Matchers
import sbt.testing.SubclassFingerprint

class TestClassRunTest extends AnyFlatSpec, Matchers:
  "display name" should "name the test class without a trailing quote" in:
    sample(testNames = Array.empty, testWildcards = Array.empty).getDisplayName shouldBe
      "test class org.example.Foo"

  "serialization" should "round-trip ordinary names" in:
    roundTrip(Array("alpha", "beta"), Array("pre"))

  it should "round-trip names that contain the old separators" in:
    roundTrip(Array("foo --- bar", "a-,-b"), Array("wild---card", "x-,-y"))

  it should "round-trip a trailing empty entry" in:
    roundTrip(Array("keep", ""), Array(""))

  it should "round-trip empty name arrays" in:
    roundTrip(Array.empty, Array.empty)

  private def roundTrip(testNames: Array[String], testWildcards: Array[String]): Unit =
    val original: TestClassRun = sample(testNames, testWildcards)
    val restored: TestClassRun = TestClassRun.read(TestClassRun.write(original))
    restored.className shouldBe original.className
    restored.explicitlySpecified shouldBe original.explicitlySpecified
    restored.testNames.toSeq shouldBe testNames.toSeq
    restored.testWildcards.toSeq shouldBe testWildcards.toSeq
    restored.fingerprint match
      case fingerprint: SubclassFingerprint =>
        fingerprint.superclassName shouldBe "org.example.Base"
        fingerprint.isModule shouldBe false
        fingerprint.requireNoArgConstructor shouldBe true
      case other => fail(s"unexpected fingerprint $other")

  private def sample(testNames: Array[String], testWildcards: Array[String]): TestClassRun =
    TestClassRun(
      framework = TestFramework.forNameSbt("ScalaTest").load,
      className = "org.example.Foo",
      fingerprint = new SubclassFingerprint:
        override val superclassName: String = "org.example.Base"
        override val isModule: Boolean = false
        override val requireNoArgConstructor: Boolean = true
      ,
      explicitlySpecified = true,
      testNames = testNames,
      testWildcards = testWildcards
    )
