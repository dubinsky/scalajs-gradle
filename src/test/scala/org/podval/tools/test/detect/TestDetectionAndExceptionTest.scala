package org.podval.tools.test.detect

import org.podval.tools.build.TestFramework
import org.podval.tools.test.exception.ExceptionConverter
import org.podval.tools.test.run.Fingerprints
import org.scalatest.exceptions.TestFailedException
import org.scalatest.flatspec.AnyFlatSpec
import org.scalatest.matchers.should.Matchers
import sbt.testing.{Fingerprint, Framework as FrameworkSBT, Runner}

class TestDetectionAndExceptionTest extends AnyFlatSpec, Matchers:
  private val dummyLoaded: TestFramework.Loaded = TestFramework.forNameSbt("ScalaTest").loaded(new FrameworkSBT:
    override def name(): String = "ScalaTest"
    override def fingerprints(): Array[Fingerprint] = Array.empty
    override def runner(args: Array[String], remoteArgs: Array[String], cl: ClassLoader): Runner = null
  )

  "FingerprintDetector" should "deduplicate equal fingerprints with matching hashCodes in a Set" in:
    val d1 = new SubclassFingerprintDetector(Fingerprints.subclass("org.example.Base", false, true), dummyLoaded)
    val d2 = new SubclassFingerprintDetector(Fingerprints.subclass("org.example.Base", false, true), dummyLoaded)
    d1 shouldBe d2
    d1.hashCode shouldBe d2.hashCode
    Set[FingerprintDetector](d1, d2) should have size 1

    val a1 = new AnnotatedFingerprintDetector(Fingerprints.annotated("org.junit.Test", false), dummyLoaded)
    val a2 = new AnnotatedFingerprintDetector(Fingerprints.annotated("org.junit.Test", false), dummyLoaded)
    a1 shouldBe a2
    a1.hashCode shouldBe a2.hashCode
    Set[FingerprintDetector](a1, a2) should have size 1

  "ClassFileDetectors.getApplicable" should "enforce requireNoArgConstructor for non-module classes" in:
    val noArgClass = new SubclassFingerprintDetector(Fingerprints.subclass("org.example.Spec", isModule = false, requireNoArgConstructor = true), dummyLoaded)
    val anyArgClass = new SubclassFingerprintDetector(Fingerprints.subclass("org.example.Spec", isModule = false, requireNoArgConstructor = false), dummyLoaded)
    val moduleSpec = new SubclassFingerprintDetector(Fingerprints.subclass("org.example.Spec", isModule = true, requireNoArgConstructor = true), dummyLoaded)

    val onlyNoArg = ClassFileDetectors.empty.add(noArgClass)
    onlyNoArg.getApplicable(isModule = false, hasPublicNoArgConstructor = false) shouldBe empty
    onlyNoArg.getApplicable(isModule = false, hasPublicNoArgConstructor = true) shouldBe Set(noArgClass)

    val allowsArgs = ClassFileDetectors.empty.add(anyArgClass)
    allowsArgs.getApplicable(isModule = false, hasPublicNoArgConstructor = false) shouldBe Set(anyArgClass)

    // Scala object `$` classes have a private `<init>()V`, so requireNoArgConstructor does not reject modules.
    val moduleDetectors = ClassFileDetectors.empty.add(moduleSpec)
    moduleDetectors.getApplicable(isModule = true, hasPublicNoArgConstructor = false) shouldBe Set(moduleSpec)

  "ExceptionConverter.toTestFailure" should "classify assertion, ScalaTest, and framework failures properly" in:
    val assertion = ExceptionConverter.toTestFailure(new AssertionError("nope"))
    assertion.getDetails.isAssertionFailure shouldBe true
    assertion.getDetails.isAssumptionFailure shouldBe false

    val scalaTestFailure = intercept[TestFailedException]:
      1 shouldBe 2
    val convertedScalaTest = ExceptionConverter.toTestFailure(scalaTestFailure)
    convertedScalaTest.getDetails.isAssertionFailure shouldBe true

    val runtime = ExceptionConverter.toTestFailure(new IllegalStateException("boom"))
    runtime.getDetails.isAssertionFailure shouldBe false
    runtime.getDetails.isAssumptionFailure shouldBe false
    runtime.getDetails.isFrameworkFailure shouldBe true
