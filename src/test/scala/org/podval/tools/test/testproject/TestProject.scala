package org.podval.tools.test.testproject

import org.gradle.testkit.runner.GradleRunner
import org.podval.tools.build.Backend
import org.podval.tools.util.Files
import scala.jdk.CollectionConverters.SeqHasAsJava
import java.io.File

// Builds whose daemon JVM arguments match share a Gradle daemon.
// Non-empty `daemonJvmArguments` that no other project uses give this project's builds a daemon of their own.
final class TestProject(
  projectName: Seq[String],
  daemonJvmArguments: Seq[String] = Seq.empty,
  extraArguments: Seq[String] = Seq.empty
):
  val projectNameString: String = projectName.mkString("-")
  val pluginProjectDir: File = TestProject.root
  val projectDir: File = Files.file(
    TestProject.root,
    Seq("build", "test-projects") ++ projectName ++ Seq(projectNameString)*
  )

  def writer(backend: Option[Backend]): TestProjectWriter = TestProjectWriter(backend match
    case None => projectDir
    case Some(backend) => File(projectDir, backend.sourceRoot)
  )

  private def gradleRunner: GradleRunner = GradleRunner
    .create
    .withProjectDir(projectDir)

  // Every nested build passes the same memory flags, so those builds share a daemon
  // unless `daemonJvmArguments` distinguishes one.
  // The default is -Xmx2g -XX:MaxMetaspaceSize=512m.
  // org.podval.tools.test.nestedMaxHeap, or ORG_PODVAL_TOOLS_TEST_NESTED_MAX_HEAP when that
  // property is absent, replaces the -Xmx size.
  private def daemonArgument: List[String] = TestProject.gradleJvmArgsOption(
    TestProject.nestedJvmArguments(
      daemonJvmArguments = daemonJvmArguments,
      property = Option(System.getProperty(TestProject.nestedMaxHeapProperty)),
      environment = Option(System.getenv(TestProject.nestedMaxHeapEnvironment))
    )
  )

  private def arguments(taskArguments: Seq[String]): java.util.List[String] =
    (daemonArgument ++ Seq("--configuration-cache") ++ extraArguments ++ taskArguments).asJava

  def test(commandLineIncludeTestNames: Seq[String]): TestResultsRetriever =
    runTests(commandLineIncludeTestNames, expectFailure = true)

  // A selection that passes uses `build`. `test` keeps `buildAndFail` for suites that contain expected failures.
  def testPassing(commandLineIncludeTestNames: Seq[String]): TestResultsRetriever =
    runTests(commandLineIncludeTestNames, expectFailure = false)

  private def runTests(patterns: Seq[String], expectFailure: Boolean): TestResultsRetriever =
    // With ZIO Test on Scala.js and Scala Native, I get:
    //  The Daemon will expire immediately since the JVM garbage collector is thrashing.
    //  The currently configured max heap space is '512 MiB' and the configured max metaspace is '384 MiB'.
    // Settings from ~/.gradle/gradle.properties do not have effect when using GradleRunner,
    // and anyway, I need to bump the memory for running on the GitHub CI...
    val javaArgument: Seq[String] = daemonArgument

    // One `--tests` flag per pattern. GradleRunner does not run a shell, so quotes would be part of the pattern.
    val testsArgument: Seq[String] = patterns.flatMap(pattern => Seq("--tests", pattern))

    // `javaArgument` already carries the daemon JVM args plus the larger heap. Do not prepend `daemonArgument` again.
    val runner = gradleRunner
      .withArguments((javaArgument ++ Seq("--configuration-cache") ++ extraArguments ++ List("clean", "test", "-i") ++ testsArgument).asJava)
      .forwardOutput
    val testOutput: String =
      if expectFailure then runner.buildAndFail.getOutput
      else runner.build.getOutput

    TestResultsRetriever(projectDir)

  def run: String = gradleRunner
    .withArguments(arguments(Seq("run")))
    .build
    .getOutput

  def buildWithoutConfigurationCache(taskArguments: String*): String = gradleRunner
    .withArguments((daemonArgument ++ taskArguments).asJava)
    .forwardOutput
    .build
    .getOutput

  def build(taskArguments: String*): String = gradleRunner
    .withArguments(arguments(taskArguments))
    .forwardOutput
    .build
    .getOutput

  def buildAndFail(taskArguments: String*): String = gradleRunner
    .withArguments(arguments(taskArguments))
    .forwardOutput
    .buildAndFail
    .getOutput

  // withEnvironment replaces the process environment, so the current environment is copied first.
  def buildWithEnvironment(environment: Map[String, String], taskArguments: String*): String =
    val merged = new java.util.HashMap[String, String](System.getenv)
    environment.foreach((key, value) => merged.put(key, value))
    gradleRunner
      .withEnvironment(merged)
      .withArguments(arguments(taskArguments))
      .forwardOutput
      .build
      .getOutput

object TestProject:
  // `build.gradle` copies the Gradle property onto the test JVM, which is where this is read.
  // The environment variable supplies the size when that property is absent.
  val nestedMaxHeapProperty: String = "org.podval.tools.test.nestedMaxHeap"
  val nestedMaxHeapEnvironment: String = "ORG_PODVAL_TOOLS_TEST_NESTED_MAX_HEAP"
  val defaultNestedMaxHeap: String = "2g"
  val nestedMaxMetaspace: String = "512m"

  private val maxHeapSize: scala.util.matching.Regex = """[0-9]+[kKmMgGtT]?""".r

  def nestedMaxHeapSize(property: Option[String], environment: Option[String]): Option[String] =
    nonBlank(property).orElse(nonBlank(environment)).map(normalizeMaxHeap)

  def normalizeMaxHeap(value: String): String =
    val size: String = value.trim.stripPrefix("-Xmx")
    if !maxHeapSize.matches(size) then
      throw IllegalArgumentException(
        s"$nestedMaxHeapProperty must be one -Xmx size such as 4g or 8g, not '$value'."
      )
    size

  def nestedJvmArguments(
    daemonJvmArguments: Seq[String],
    property: Option[String],
    environment: Option[String]
  ): Seq[String] =
    val heap: String = nestedMaxHeapSize(property, environment).getOrElse(defaultNestedMaxHeap)
    Seq(s"-Xmx$heap", s"-XX:MaxMetaspaceSize=$nestedMaxMetaspace") ++ daemonJvmArguments

  def gradleJvmArgsOption(jvmArguments: Seq[String]): List[String] =
    if jvmArguments.isEmpty then List.empty
    else List(s"-Dorg.gradle.jvmargs=${jvmArguments.mkString(" ")}")

  private def nonBlank(value: Option[String]): Option[String] =
    value.map(_.trim).filter(_.nonEmpty)

  def root: File = Files.url2file(getClass.getResource("/org/podval/tools/test/testproject/anchor.txt"))
    .getParentFile // testproject
    .getParentFile // test
    .getParentFile // tools
    .getParentFile // podval
    .getParentFile // org
    .getParentFile // test
    .getParentFile // resources
    .getParentFile // build
    .getParentFile
