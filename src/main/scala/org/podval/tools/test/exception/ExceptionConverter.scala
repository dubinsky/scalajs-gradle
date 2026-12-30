package org.podval.tools.test.exception

import org.gradle.api.internal.tasks.testing.DefaultTestFailure
import org.gradle.api.tasks.testing.TestFailure
import scala.annotation.tailrec

// Inspired by org.gradle.api.internal.tasks.testing.junit.JUnitTestEventAdapter;
// see https://github.com/gradle/gradle/blob/master/platforms/jvm/testing-jvm-infrastructure/src/main/java/org/gradle/api/internal/tasks/testing/junit/JUnitTestEventAdapter.java
// Uses reflection and walks the superclass chain so subclasses are handled without compile-time
// dependencies on test frameworks, while staying Scala 2.12 worker-safe.
object ExceptionConverter:
  def toTestFailure(throwable: Throwable): TestFailure =
    val cls: Class[?] = throwable.getClass
    if hasSuperclass(cls, "org.junit.ComparisonFailure") ||
       hasSuperclass(cls, "junit.framework.ComparisonFailure")
    then
      TestFailure.fromTestAssertionFailure(
        throwable,
        invokeString(throwable, "getExpected"),
        invokeString(throwable, "getActual")
      )
    else if hasSuperclass(cls, "munit.ComparisonFailException") then
      TestFailure.fromTestAssertionFailure(
        throwable,
        invokeString(throwable, "expected"),
        invokeString(throwable, "obtained")
      )
    else if hasSuperclass(cls, "org.opentest4j.AssertionFailedError") then
      TestFailure.fromTestAssertionFailure(
        throwable,
        if invokeBoolean(throwable, "isExpectedDefined") then valueWrapperString(invoke(throwable, "getExpected")) else null,
        if invokeBoolean(throwable, "isActualDefined") then valueWrapperString(invoke(throwable, "getActual")) else null
      )
    else if hasSuperclass(cls, "org.junit.internal.AssumptionViolatedException") ||
            hasSuperclass(cls, "org.opentest4j.TestAbortedException")
    then
      DefaultTestFailure.fromTestAssumptionFailure(throwable)
    else if throwable.isInstanceOf[AssertionError] ||
            hasSuperclass(cls, "org.scalatest.exceptions.TestFailedException") ||
            hasSuperclass(cls, "munit.FailException") ||
            hasSuperclass(cls, "weaver.AssertionException")
    then
      TestFailure.fromTestAssertionFailure(throwable, null, null)
    else
      TestFailure.fromTestFrameworkFailure(throwable)

  @tailrec
  private def hasSuperclass(cls: Class[?], name: String): Boolean =
    if cls == null then false
    else if cls.getName == name then true
    else hasSuperclass(cls.getSuperclass, name)

  private def invoke(target: AnyRef, methodName: String): AnyRef =
    try target.getClass.getMethod(methodName).invoke(target)
    catch case _: ReflectiveOperationException | _: SecurityException => null

  private def invokeString(target: AnyRef, methodName: String): String =
    val value: AnyRef = invoke(target, methodName)
    if value == null then null else value.toString

  private def invokeBoolean(target: AnyRef, methodName: String): Boolean =
    val value: AnyRef = invoke(target, methodName)
    value match
      case b: java.lang.Boolean => b.booleanValue
      case _ => false

  private def valueWrapperString(wrapper: AnyRef): String =
    if wrapper == null then null
    else invokeString(wrapper, "getStringRepresentation")
