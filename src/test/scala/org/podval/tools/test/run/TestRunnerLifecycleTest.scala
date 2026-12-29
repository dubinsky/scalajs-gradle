package org.podval.tools.test.run

import org.gradle.api.internal.tasks.testing.{DefaultTestOutputEvent, DefaultTestSuiteDescriptor, TestCompleteEvent,
  TestDescriptorInternal, TestResultProcessor, TestStartEvent}
import org.gradle.api.internal.tasks.testing.results.{StateTrackingTestResultProcessor, TestListenerInternal}
import org.gradle.api.logging.LogLevel
import org.gradle.api.tasks.testing.{TestFailure, TestMetadataEvent, TestOutputEvent, TestResult}
import org.gradle.api.tasks.testing.TestResult.ResultType
import org.gradle.internal.id.{CompositeIdGenerator, LongIdGenerator}
import org.gradle.internal.time.Clock
import org.podval.tools.build.{Output, TestFramework}
import org.scalatest.flatspec.AnyFlatSpec
import org.scalatest.matchers.should.Matchers
import sbt.testing.{Event, EventHandler as SbtEventHandler, Fingerprint, Framework as FrameworkSBT, Logger,
  NestedTestSelector, OptionalThrowable, Runner, Selector, Status, SubclassFingerprint, SuiteSelector, Task, TaskDef,
  TestSelector}
import scala.collection.mutable.ListBuffer

class TestRunnerLifecycleTest extends AnyFlatSpec, Matchers:
  private given CanEqual[ResultType, ResultType] = CanEqual.derived
  private val sampleFingerprint: SubclassFingerprint = new SubclassFingerprint:
    override val superclassName: String = "org.example.Base"
    override val isModule: Boolean = false
    override val requireNoArgConstructor: Boolean = true

  private final class FakeClock(private var now: Long) extends Clock:
    override def getCurrentTime: Long = now
    def advance(millis: Long): Unit = now += millis

  private final class RecordingListener extends TestListenerInternal:
    val events: ListBuffer[String] = ListBuffer.empty
    val completedResults: ListBuffer[(TestDescriptorInternal, TestResult, TestCompleteEvent)] = ListBuffer.empty
    val startEvents: ListBuffer[(TestDescriptorInternal, TestStartEvent)] = ListBuffer.empty

    override def started(descriptor: TestDescriptorInternal, startEvent: TestStartEvent): Unit =
      events += s"started:${descriptor.getClassName}:${descriptor.getName}"
      startEvents += ((descriptor, startEvent))

    override def completed(
      descriptor: TestDescriptorInternal,
      result: TestResult,
      completeEvent: TestCompleteEvent
    ): Unit =
      events += s"completed:${descriptor.getClassName}:${descriptor.getName}:${result.getResultType}"
      completedResults += ((descriptor, result, completeEvent))

    override def output(descriptor: TestDescriptorInternal, event: TestOutputEvent): Unit = ()
    override def metadata(descriptor: TestDescriptorInternal, event: TestMetadataEvent): Unit = ()

  private def newProcessor(clock: Clock): (TestResultProcessorEx, RecordingListener) =
    val listener = new RecordingListener
    val tracking = new StateTrackingTestResultProcessor(listener)
    val idGenerator = new CompositeIdGenerator(Long.box(1L), new LongIdGenerator)
    val output = Output(LogLevel.INFO, isRunningInIntelliJ = false, logSource = "test")
    (TestResultProcessorEx(tracking, output, clock, idGenerator), listener)

  private def mkEvent(
    className: String,
    eventSelector: Selector,
    eventStatus: Status,
    eventDuration: Long,
    failureThrowable: Option[Throwable] = None
  ): Event = new Event:
    override def fullyQualifiedName: String = className
    override def fingerprint: Fingerprint = sampleFingerprint
    override def selector: Selector = eventSelector
    override def status: Status = eventStatus
    override def throwable: OptionalThrowable = failureThrowable.fold(new OptionalThrowable)(new OptionalThrowable(_))
    override def duration: Long = eventDuration

  "RunTestClass and EventHandler" should "complete failed tests immediately with accurate duration and clamp -1 duration" in:
    val clock = new FakeClock(10_000L)
    val (processor, listener) = newProcessor(clock)
    val suiteTaskDef = new TaskDef("org.example.Suite", sampleFingerprint, false, Array(new SuiteSelector))
    val task = new Task:
      override def tags(): Array[String] = Array.empty
      override def taskDef(): TaskDef = suiteTaskDef
      override def execute(eventHandler: SbtEventHandler, loggers: Array[Logger]): Array[Task] =
        clock.advance(50L)
        eventHandler.handle(mkEvent(
          "org.example.Suite",
          new TestSelector("failing"),
          Status.Failure,
          eventDuration = 25L,
          failureThrowable = Some(new AssertionError("boom"))
        ))
        // Simulate a slow second test after the failure.
        clock.advance(5_000L)
        eventHandler.handle(mkEvent(
          "org.example.Suite",
          new TestSelector("unknownDuration"),
          Status.Success,
          eventDuration = -1L
        ))
        Array.empty

    RunTestClass(
      testResultProcessor = processor,
      frameworkUsesTestSelectorAsNested = false,
      parentId = null,
      selectors = Selectors.Suite,
      task = task
    ).run()

    val failedStart = listener.startEvents.find(_._1.getName == "failing").get._2
    val failedComplete = listener.completedResults.find(_._1.getName == "failing").get
    failedComplete._2.getResultType shouldBe ResultType.FAILURE
    (failedComplete._3.getEndTime - failedStart.getStartTime) shouldBe 25L

    val unknownStart = listener.startEvents.find(_._1.getName == "unknownDuration").get._2
    val unknownComplete = listener.completedResults.find(_._1.getName == "unknownDuration").get
    unknownComplete._2.getResultType shouldBe ResultType.SUCCESS
    unknownStart.getStartTime shouldBe unknownComplete._3.getEndTime

    // Failed test must have completed before the subsequent test started.
    val failedCompletedIdx = listener.events.indexOf("completed:org.example.Suite:failing:FAILURE")
    val nextStartedIdx = listener.events.indexOf("started:org.example.Suite:unknownDuration")
    failedCompletedIdx should be >= 0
    nextStartedIdx should be > failedCompletedIdx

  it should "explicitly complete nested test suites before the enclosing suite completes" in:
    val clock = new FakeClock(1_000L)
    val (processor, listener) = newProcessor(clock)
    val outerTaskDef = new TaskDef("org.example.Outer", sampleFingerprint, false, Array(new SuiteSelector))
    val task = new Task:
      override def tags(): Array[String] = Array.empty
      override def taskDef(): TaskDef = outerTaskDef
      override def execute(eventHandler: SbtEventHandler, loggers: Array[Logger]): Array[Task] =
        eventHandler.handle(mkEvent(
          "org.example.Outer",
          new NestedTestSelector("org.example.Nested", "ok"),
          Status.Success,
          eventDuration = 5L
        ))
        Array.empty

    RunTestClass(
      testResultProcessor = processor,
      frameworkUsesTestSelectorAsNested = false,
      parentId = null,
      selectors = Selectors.Suite,
      task = task
    ).run()

    // Nested suite should complete as SUCCESS (not synthetic SKIPPED from ensureChildrenCompleted)
    // and strictly before Outer completes.
    val nestedComplete = listener.completedResults.find(_._1.getName == "org.example.Nested").get
    nestedComplete._2.getResultType shouldBe ResultType.SUCCESS

    val nestedIdx = listener.events.indexOf("completed:org.example.Nested:org.example.Nested:SUCCESS")
    val outerIdx = listener.events.indexOf("completed:org.example.Outer:org.example.Outer:SUCCESS")
    nestedIdx should be >= 0
    outerIdx should be > nestedIdx

  "RunTestDefinitionProcessor" should "call runner.done() at most once across stopNow() and stop() and allow 0 tasks" in:
    var doneCount: Int = 0
    val fakeFrameworkSbt: FrameworkSBT = new FrameworkSBT:
      override def name(): String = "ScalaTest"
      override def fingerprints(): Array[Fingerprint] = Array(sampleFingerprint)
      override def runner(runnerArgs: Array[String], runnerRemoteArgs: Array[String], testClassLoader: ClassLoader): Runner =
        new Runner:
          override def args(): Array[String] = runnerArgs
          override def remoteArgs(): Array[String] = runnerRemoteArgs
          override def tasks(taskDefs: Array[TaskDef]): Array[Task] = Array.empty
          override def done(): String =
            doneCount += 1
            "summary"

    val loaded = TestFramework.forNameSbt("ScalaTest").loaded(fakeFrameworkSbt)
    val clock = new FakeClock(1_000L)
    val idGenerator = new CompositeIdGenerator(Long.box(1L), new LongIdGenerator)
    val output = Output(LogLevel.INFO, isRunningInIntelliJ = false, logSource = "test")
    val recordedOutputs = ListBuffer.empty[(AnyRef, String)]
    val sink = new TestResultProcessor:
      override def started(test: TestDescriptorInternal, event: TestStartEvent): Unit = ()
      override def completed(testId: AnyRef, event: TestCompleteEvent): Unit = ()
      override def failure(testId: AnyRef, failure: TestFailure): Unit = ()
      override def output(testId: AnyRef, event: TestOutputEvent): Unit =
        recordedOutputs += ((testId, event.getMessage))

    val processor = RunTestDefinitionProcessor[TestClassRun](
      includeTags = Array.empty,
      excludeTags = Array.empty,
      output = output,
      dryRun = false,
      idGenerator = idGenerator,
      clock = clock,
      isJvm = true
    )
    processor.startProcessing(sink)
    processor.processTestDefinition(TestClassRun(
      framework = loaded,
      className = "org.example.EmptySuite",
      fingerprint = sampleFingerprint,
      explicitlySpecified = false,
      testNames = Array.empty,
      testWildcards = Array.empty
    ))

    processor.stopNow()
    processor.stop()

    doneCount shouldBe 1
    recordedOutputs.count(_._2.contains("summary")) shouldBe 1

  "FixRootTestSuiteOutputTestResultProcessor" should "accept String testIds and rewrite the root placeholder" in:
    val recorded = ListBuffer.empty[AnyRef]
    val delegate = new TestResultProcessor:
      override def started(test: TestDescriptorInternal, event: TestStartEvent): Unit = ()
      override def completed(testId: AnyRef, event: TestCompleteEvent): Unit = ()
      override def failure(testId: AnyRef, failure: TestFailure): Unit = ()
      override def output(testId: AnyRef, event: TestOutputEvent): Unit = recorded += testId

    val processor = new FixRootTestSuiteOutputTestResultProcessor(delegate)
    val event = new DefaultTestOutputEvent(1L, TestOutputEvent.Destination.StdOut, "hello\n")

    // String id before root started must not throw ClassCastException.
    processor.output("string-root-id", event)
    processor.started(new DefaultTestSuiteDescriptor("actual-root-id", "Root"), new TestStartEvent(1L))
    processor.output(RunTestDefinitionProcessor.rootTestSuiteIdPlaceholder, event)
    processor.output("other-string-id", event)

    recorded.map(_.toString).toList shouldBe List("string-root-id", "actual-root-id", "other-string-id")
