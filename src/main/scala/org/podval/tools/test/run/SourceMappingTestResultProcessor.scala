package org.podval.tools.test.run

import org.gradle.api.internal.tasks.testing.TestResultProcessor
import org.gradle.api.tasks.testing.TestFailure
import org.podval.tools.build.SourceMapper

final class SourceMappingTestResultProcessor(
  delegate: TestResultProcessor,
  sourceMapper: Option[SourceMapper]
) extends DelegatingTestResultProcessor(delegate):

  override def failure(testId: AnyRef, testFailure: TestFailure): Unit = super.failure(
    testId,
    sourceMapper.fold(testFailure)(_.sourceMap(testFailure))
  )
