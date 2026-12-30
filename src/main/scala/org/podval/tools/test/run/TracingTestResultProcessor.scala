package org.podval.tools.test.run

import org.gradle.api.internal.tasks.testing.{TestCompleteEvent, TestDescriptorInternal, TestResultProcessor, TestStartEvent}
import org.gradle.api.logging.{Logger, Logging}
import org.gradle.api.tasks.testing.TestFailure

class TracingTestResultProcessor(
  delegate: TestResultProcessor
) extends DelegatingTestResultProcessor(delegate):
  private val logger: Logger = Logging.getLogger(getClass)

  private def trace(message: => String): Unit =
    if logger.isDebugEnabled then
      logger.debug("TracingTestResultProcessor: {}", Array[AnyRef](message)*)

  // Not tracing output: it already gets printed at level INFO by Gradle.

  override def started(test: TestDescriptorInternal, event: TestStartEvent): Unit =
    trace(s"started: id=${test.getId} $test parentId=${event.getParentId} isComposite=${test.isComposite}")
    super.started(test, event)

  override def completed(testId: AnyRef, event: TestCompleteEvent): Unit =
    trace(s"completed: id=$testId resultType=${event.getResultType}")
    super.completed(testId, event)

  override def failure(testId: AnyRef, failure: TestFailure): Unit =
    trace(s"failure: id=$testId ${Option(failure.getRawFailure).map(_.getCause).orNull}")
    super.failure(testId, failure)
