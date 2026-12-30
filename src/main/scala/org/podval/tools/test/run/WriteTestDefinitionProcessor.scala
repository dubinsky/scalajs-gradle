package org.podval.tools.test.run

import org.gradle.api.internal.tasks.testing.{ClassTestDefinition, TestDefinition, TestDefinitionProcessor}

class WriteTestDefinitionProcessor[D <: TestDefinition](
  delegate: TestDefinitionProcessor[D]
) extends DelegatingTestDefinitionProcessor[D](delegate):
  override def processTestDefinition(testDefinition: D): Unit =
    val testClassRun: TestClassRun = testDefinition.asInstanceOf[TestClassRun]
    super.processTestDefinition(
      ClassTestDefinition(
        TestClassRun.write(
          testClassRun
        )
      ).asInstanceOf[D]
    )
