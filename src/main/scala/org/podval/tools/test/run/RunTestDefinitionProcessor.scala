package org.podval.tools.test.run

import org.gradle.api.internal.tasks.testing.{TestDefinition, TestDefinitionProcessor, TestResultProcessor}
import org.gradle.api.logging.LogLevel
import org.gradle.internal.id.CompositeIdGenerator.CompositeId
import org.gradle.internal.id.IdGenerator
import org.gradle.internal.time.Clock
import org.podval.tools.build.{Output, TestFramework}
import org.podval.tools.util.Scala212Collections.{arrayAppend, arrayConcat, arrayFind, arrayForEach}
import sbt.testing.{Runner, Task, TaskDef}
import scala.util.control.NonFatal

object RunTestDefinitionProcessor:
  val rootTestSuiteIdPlaceholder: CompositeId = CompositeId(0L, 0L)

final class RunTestDefinitionProcessor[D <: TestDefinition](
  includeTags: Array[String],
  excludeTags: Array[String],
  args: Array[String] = Array.empty,
  output: Output,
  dryRun: Boolean,
  idGenerator: IdGenerator[?],
  clock: Clock,
  isJvm: Boolean,
  reportsDirectory: String = ""
) extends TestDefinitionProcessor[D]:

  private var testResultProcessorOpt: Option[TestResultProcessor] = None

  override def startProcessing(testResultProcessor: TestResultProcessor): Unit =
    testResultProcessorOpt = Some(testResultProcessor)

  private lazy val testResultProcessor: TestResultProcessorEx = TestResultProcessorEx(
    testResultProcessorOpt.get,
    output,
    clock,
    idGenerator
  )

  private var runners: Array[(String, Runner)] = Array.empty

  private def getRunner(framework: TestFramework.Loaded): Runner = synchronized:
    arrayFind(runners, _._1 == framework.nameSbt).map(_._2).getOrElse:
      val frameworkArgs: Array[String] = arrayConcat(
        framework.framework.additionalOptions(isJvm, reportsDirectory),
        framework.framework.tagOptions.map(_.args(includeTags, excludeTags)).getOrElse(Array.empty)
      )
      val runnerArgs: Array[String] = arrayConcat(frameworkArgs, args)
      val runner: Runner = framework.runner(runnerArgs)
      runners = arrayAppend(runners, (framework.nameSbt, runner))
      runner

  override def stop(): Unit =
    val toStop: Array[(String, Runner)] = synchronized:
      val current: Array[(String, Runner)] = runners
      runners = Array.empty
      current
    var firstFailure: Throwable = null
    arrayForEach(toStop, (entry: (String, Runner)) =>
      try
        val summary: String = entry._2.done
        if summary != null && !summary.isBlank then testResultProcessor.output(
          testId = RunTestDefinitionProcessor.rootTestSuiteIdPlaceholder,
          annotation = "test framework summary",
          logLevel = LogLevel.INFO,
          message = s"[${TestFramework.forNameSbt(entry._1).name}]\n$summary"
        )
      catch case NonFatal(throwable) =>
        if firstFailure == null then firstFailure = throwable
        else firstFailure.addSuppressed(throwable)
    )
    if firstFailure != null then throw firstFailure

  @volatile private var stoppedNow: Boolean = false

  override def stopNow(): Unit =
    stoppedNow = true
    stop()

  override def processTestDefinition(testDefinition: D): Unit = if !stoppedNow then
    val testClassRun: TestClassRun = testDefinition.asInstanceOf[TestClassRun]
    val selectors: Selectors = Selectors(testClassRun.testNames, testClassRun.testWildcards)
    val taskDef: TaskDef = TaskDef(
      testClassRun.className,
      testClassRun.fingerprint,
      testClassRun.explicitlySpecified,
      selectors.selectors
    )

    val tasks: Array[Task] =
      if dryRun
      then Array(DryRunSbtTask(taskDef))
      else getRunner(testClassRun.framework).tasks(Array(taskDef))

    arrayForEach(tasks, (task: Task) =>
      require(TaskDefs.equal(task.taskDef, taskDef))
      RunTestClass(
        testResultProcessor = testResultProcessor,
        frameworkUsesTestSelectorAsNested = testClassRun.framework.framework.usesTestSelectorAsNested,
        parentId = null,
        selectors = selectors,
        task = task
      ).run()
    )
