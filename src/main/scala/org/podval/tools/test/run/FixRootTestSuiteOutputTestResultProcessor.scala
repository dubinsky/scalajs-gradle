package org.podval.tools.test.run

import org.gradle.api.internal.tasks.testing.{TestDescriptorInternal, TestResultProcessor, TestStartEvent}
import org.gradle.api.tasks.testing.TestOutputEvent
import org.gradle.internal.id.CompositeIdGenerator.CompositeId

class FixRootTestSuiteOutputTestResultProcessor(
  delegate: TestResultProcessor
) extends DelegatingTestResultProcessor(delegate):

  @volatile private var rootId: Option[AnyRef] = None

  override def started(test: TestDescriptorInternal, event: TestStartEvent): Unit =
    if rootId.isEmpty then rootId = Some(test.getId)
    super.started(test, event)

  override def output(testId: AnyRef, event: TestOutputEvent): Unit =
    given CanEqual[CompositeId, CompositeId] = CanEqual.derived
    val testIdEffective: AnyRef = testId match
      case id: CompositeId if id == RunTestDefinitionProcessor.rootTestSuiteIdPlaceholder =>
        rootId.getOrElse(testId)
      case _ => testId
    super.output(testIdEffective, event)
