package org.podval.tools.test.run

import org.scalatest.flatspec.AnyFlatSpec
import org.scalatest.matchers.should.Matchers
import sbt.testing.{NestedSuiteSelector, NestedTestSelector, SuiteSelector, TestSelector}

class WorkerHashCodeTest extends AnyFlatSpec, Matchers:
  "worker case classes" should "keep hashCode consistent with equals" in:
    val failure: Throwable = new RuntimeException("boom")
    check(Result.Failure(failure), Result.Failure(failure))
    check(Result.Skipped(true), Result.Skipped(true))
    check(Result.Skipped(false), Result.Skipped(false))

    val suite: NestedSuiteSelector = new NestedSuiteSelector("suite")
    check(Selectors.NestedSuite(suite), Selectors.NestedSuite(suite))

    val test: TestSelector = new TestSelector("alpha")
    check(Selectors.Test(test), Selectors.Test(test))

    val nested: NestedTestSelector = new NestedTestSelector("suite", "alpha")
    check(Selectors.NestedTest(nested), Selectors.NestedTest(nested))

    val selectors: Array[sbt.testing.Selector] = Array(new SuiteSelector, test)
    val tests: Selectors.Tests = Selectors.Tests(selectors)
    check(tests, tests)
    // Case-class equals uses Array reference equality.
    Selectors.Tests(Array(new SuiteSelector, test)) should not be tests

  private def check[A](left: A, right: A): Unit =
    left.equals(right) shouldBe true
    left.hashCode shouldBe right.hashCode
    Set(left).contains(right) shouldBe true
