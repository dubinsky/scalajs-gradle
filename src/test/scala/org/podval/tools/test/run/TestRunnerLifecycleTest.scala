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

  it should "preserve dots in MUnit/JUnit4 test names without creating bogus nested suites" in:
    val clock = new FakeClock(2_000L)
    val (processor, listener) = newProcessor(clock)
    val suiteTaskDef = new TaskDef("org.example.MUnitSuite", sampleFingerprint, false, Array(new SuiteSelector))
    val task = new Task:
      override def tags(): Array[String] = Array.empty
      override def taskDef(): TaskDef = suiteTaskDef
      override def execute(eventHandler: SbtEventHandler, loggers: Array[Logger]): Array[Task] =
        eventHandler.handle(mkEvent(
          "org.example.MUnitSuite",
          new TestSelector("org.example.MUnitSuite.handles v1.2"),
          Status.Success,
          eventDuration = 3L
        ))
        Array.empty

    RunTestClass(
      testResultProcessor = processor,
      frameworkUsesTestSelectorAsNested = true,
      parentId = null,
      selectors = Selectors.Suite,
      task = task
    ).run()

    val names = listener.completedResults.map(r => (r._1.getClassName, r._1.getName, r._2.getResultType))
    names should contain(("org.example.MUnitSuite", "handles v1.2", ResultType.SUCCESS))
    names.exists(_._1.contains("handles v1")) shouldBe false

  it should "report suite-level failures instead of swallowing them" in:
    val clock = new FakeClock(3_000L)
    val (processor, listener) = newProcessor(clock)
    val suiteTaskDef = new TaskDef("org.example.AbortedSuite", sampleFingerprint, false, Array(new SuiteSelector))
    val task = new Task:
      override def tags(): Array[String] = Array.empty
      override def taskDef(): TaskDef = suiteTaskDef
      override def execute(eventHandler: SbtEventHandler, loggers: Array[Logger]): Array[Task] =
        eventHandler.handle(mkEvent(
          "org.example.AbortedSuite",
          new SuiteSelector,
          Status.Error,
          eventDuration = 1L,
          failureThrowable = Some(new RuntimeException("beforeAll boom"))
        ))
        Array.empty

    RunTestClass(
      testResultProcessor = processor,
      frameworkUsesTestSelectorAsNested = false,
      parentId = null,
      selectors = Selectors.Suite,
      task = task
    ).run()

    val suiteResult = listener.completedResults.find(_._1.getName == "org.example.AbortedSuite").get
    suiteResult._2.getResultType shouldBe ResultType.FAILURE

  it should "report SKIPPED and throwable-less FAILURE on nested single-test tasks" in:
    val clock = new FakeClock(4_000L)
    val (processor, listener) = newProcessor(clock)
    val skippedSel = new NestedTestSelector("org.example.PropSuite", "skippedProp")
    val failedSel = new NestedTestSelector("org.example.PropSuite", "failedProp")

    def singleTask(sel: NestedTestSelector, status: Status): Task = new Task:
      override def tags(): Array[String] = Array.empty
      override def taskDef(): TaskDef = new TaskDef("org.example.PropSuite", sampleFingerprint, false, Array(sel))
      override def execute(eventHandler: SbtEventHandler, loggers: Array[Logger]): Array[Task] =
        eventHandler.handle(mkEvent("org.example.PropSuite", sel, status, eventDuration = 1L))
        Array.empty

    RunTestClass(processor, false, null, Selectors(skippedSel), singleTask(skippedSel, Status.Skipped)).run()
    RunTestClass(processor, false, null, Selectors(failedSel), singleTask(failedSel, Status.Failure)).run()

    listener.completedResults.find(_._1.getName == "skippedProp").get._2.getResultType shouldBe ResultType.SKIPPED
    listener.completedResults.find(_._1.getName == "failedProp").get._2.getResultType shouldBe ResultType.FAILURE

  it should "handle concurrent events from parallel test threads safely" in:
    val clock = new FakeClock(5_000L)
    val (processor, listener) = newProcessor(clock)
    val suiteTaskDef = new TaskDef("org.example.ParallelSuite", sampleFingerprint, false, Array(new SuiteSelector))
    val threads = 8
    val perThread = 10
    val task = new Task:
      override def tags(): Array[String] = Array.empty
      override def taskDef(): TaskDef = suiteTaskDef
      override def execute(eventHandler: SbtEventHandler, loggers: Array[Logger]): Array[Task] =
        val latch = new java.util.concurrent.CountDownLatch(1)
        val workers = (1 to threads).map: t =>
          new Thread(() => {
            latch.await()
            (1 to perThread).foreach: i =>
              eventHandler.handle(mkEvent(
                "org.example.ParallelSuite",
                new NestedTestSelector(s"org.example.Nested$t", s"test-$i"),
                Status.Success,
                eventDuration = 1L
              ))
          })
        workers.foreach(_.start())
        latch.countDown()
        workers.foreach(_.join())
        Array.empty

    RunTestClass(processor, false, null, Selectors.Suite, task).run()

    val leafCount = listener.completedResults.count(r => r._1.getName.startsWith("test-"))
    leafCount shouldBe threads * perThread

  "RunTestDefinitionProcessor.stop" should "stop all runners even when one throws and tolerate null summaries" in:
    var secondDone = false
    def mkFramework(sbtName: String, onDone: () => String): TestFramework.Loaded =
      TestFramework.forNameSbt(sbtName).loaded(new FrameworkSBT:
        override def name(): String = sbtName
        override def fingerprints(): Array[Fingerprint] = Array(sampleFingerprint)
        override def runner(runnerArgs: Array[String], runnerRemoteArgs: Array[String], cl: ClassLoader): Runner = new Runner:
          override def args(): Array[String] = runnerArgs
          override def remoteArgs(): Array[String] = runnerRemoteArgs
          override def tasks(taskDefs: Array[TaskDef]): Array[Task] = Array.empty
          override def done(): String = onDone()
      )

    val fw1 = mkFramework("ScalaTest", () => throw new RuntimeException("done failed"))
    val fw2 = mkFramework("munit", () => { secondDone = true; null })
    val clock = new FakeClock(1_000L)
    val idGenerator = new CompositeIdGenerator(Long.box(1L), new LongIdGenerator)
    val output = Output(LogLevel.INFO, isRunningInIntelliJ = false, logSource = "test")
    val sink = new TestResultProcessor:
      override def started(test: TestDescriptorInternal, event: TestStartEvent): Unit = ()
      override def completed(testId: AnyRef, event: TestCompleteEvent): Unit = ()
      override def failure(testId: AnyRef, failure: TestFailure): Unit = ()
      override def output(testId: AnyRef, event: TestOutputEvent): Unit = ()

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
    processor.processTestDefinition(TestClassRun(fw1, "org.example.A", sampleFingerprint, false, Array.empty, Array.empty))
    processor.processTestDefinition(TestClassRun(fw2, "org.example.B", sampleFingerprint, false, Array.empty, Array.empty))

    intercept[RuntimeException]:
      processor.stop()
    secondDone shouldBe true

  "TracingTestResultProcessor" should "not fail when TestFailure.getRawFailure is null" in:
    var forwarded = false
    val delegate = new TestResultProcessor:
      override def started(test: TestDescriptorInternal, event: TestStartEvent): Unit = ()
      override def completed(testId: AnyRef, event: TestCompleteEvent): Unit = ()
      override def failure(testId: AnyRef, failure: TestFailure): Unit = forwarded = true
      override def output(testId: AnyRef, event: TestOutputEvent): Unit = ()

    val processor = new TracingTestResultProcessor(delegate)
    val nullRawFailure = new TestFailure:
      override def getCauses: java.util.List[TestFailure] = java.util.Collections.emptyList()
      override def getRawFailure: Throwable = null
      override def getDetails: org.gradle.api.tasks.testing.TestFailureDetails = null
    processor.failure("id-1", nullRawFailure)
    forwarded shouldBe true

  "Non-forking Scala.js test" should "ignore forkEvery > 0 instead of duplicating non-forking worker ids" in:
    val scala3 = org.podval.tools.build.ScalaBinaryVersion.Scala3WithScala3Library.scalaVersionDefault
    val project = org.podval.tools.test.testproject.TestProject(Seq("test-lifecycle", "js-fork-every"))
    val writer = project.writer(None)
    writer.writeSettings(Seq(
      org.podval.tools.test.testproject.Fragments.settingsManagement,
      org.podval.tools.test.testproject.Fragments.rootProjectName("js-fork-every"),
      org.podval.tools.test.testproject.Fragments.includeScalaJsPluginBuild
    ))
    writer.writeProperties(Seq(org.podval.tools.build.Backend.property -> "js"))
    writer.writeBuild(Seq(
      org.podval.tools.test.testproject.Fragments.applyScalaJsPlugin,
      org.podval.tools.test.testproject.Fragments.scalaVersion(scala3),
      """dependencies {
        |  testImplementation scalaBackend.junit4()
        |}
        |test {
        |  forkEvery = 1
        |}
        |""".stripMargin
    ))
    org.podval.tools.util.Files.write(
      java.io.File(project.projectDir, "src/test/scala/example/FirstTest.scala"),
      """package example
        |import org.junit.Test
        |class FirstTest { @Test def one(): Unit = () }
        |""".stripMargin
    )
    org.podval.tools.util.Files.write(
      java.io.File(project.projectDir, "src/test/scala/example/SecondTest.scala"),
      """package example
        |import org.junit.Test
        |class SecondTest { @Test def two(): Unit = () }
        |""".stripMargin
    )
    val output = project.build("test")
    output should include("BUILD SUCCESSFUL")
    val results = org.podval.tools.test.testproject.TestResultsRetriever(project.projectDir).testResults(None).map(_.getClassName).toSet
    results shouldBe Set("example.FirstTest", "example.SecondTest")
