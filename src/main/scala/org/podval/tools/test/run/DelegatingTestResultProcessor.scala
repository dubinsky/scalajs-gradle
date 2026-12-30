package org.podval.tools.test.run

import org.gradle.api.internal.tasks.testing.{TestCompleteEvent, TestDescriptorInternal, TestResultProcessor, TestStartEvent}
import org.gradle.api.tasks.testing.{TestFailure, TestOutputEvent}

abstract class DelegatingTestResultProcessor(
  protected val delegate: TestResultProcessor
) extends TestResultProcessor:
  override def started(test: TestDescriptorInternal, event: TestStartEvent): Unit =
    delegate.started(test, event)

  override def completed(testId: AnyRef, event: TestCompleteEvent): Unit =
    delegate.completed(testId, event)

  override def output(testId: AnyRef, event: TestOutputEvent): Unit =
    delegate.output(testId, event)

  override def failure(testId: AnyRef, failure: TestFailure): Unit =
    delegate.failure(testId, failure)
