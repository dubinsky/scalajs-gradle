package org.podval.tools.test.exception

import munit.ComparisonFailException
import org.gradle.api.tasks.testing.TestFailure

object MUnitComparisonFailExceptionConverter extends ExceptionConverter:
  override def toTestFailure(throwable: Throwable): TestFailure =
    val exception: ComparisonFailException = throwable.asInstanceOf[ComparisonFailException]
    TestFailure.fromTestAssertionFailure(
      exception,
      String.valueOf(exception.expected),
      String.valueOf(exception.obtained)
    )
