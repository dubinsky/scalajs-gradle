package org.podval.tools.test.run

import org.gradle.api.internal.tasks.testing.{TestDefinition, TestDefinitionProcessor, TestResultProcessor}

abstract class DelegatingTestDefinitionProcessor[D <: TestDefinition](
  protected val delegate: TestDefinitionProcessor[D]
) extends TestDefinitionProcessor[D]:
  override def startProcessing(testResultProcessor: TestResultProcessor): Unit =
    delegate.startProcessing(testResultProcessor)

  override def processTestDefinition(testDefinition: D): Unit =
    delegate.processTestDefinition(testDefinition)

  override def stopNow(): Unit =
    delegate.stopNow()

  override def stop(): Unit =
    delegate.stop()
