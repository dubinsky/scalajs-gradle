package org.podval.tools.test.run

import org.gradle.api.internal.tasks.testing.TestDefinition

class ReadTestDefinitionProcessor[D <: TestDefinition](
  delegate: RunTestDefinitionProcessor[D]
) extends DelegatingTestDefinitionProcessor[D](delegate):
  override def processTestDefinition(testDefinition: D): Unit = super.processTestDefinition(
    TestClassRun.read(testDefinition.getId).asInstanceOf[D]
  )
