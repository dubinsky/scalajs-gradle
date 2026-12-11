package org.podval.tools.test.testproject

import org.gradle.testkit.runner.GradleRunner
import org.podval.tools.build.Backend
import org.podval.tools.util.Files
import scala.jdk.CollectionConverters.SeqHasAsJava
import java.io.File

// Builds whose daemon JVM arguments match share a Gradle daemon.
// Non-empty `daemonJvmArguments` that no other project uses give this project's builds a daemon of their own.
final class TestProject(projectName: Seq[String], daemonJvmArguments: Seq[String] = Seq.empty):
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

  private def jvmArgsArgument(jvmArguments: Seq[String]): List[String] =
    if jvmArguments.isEmpty then List.empty else List(s"-Dorg.gradle.jvmargs=${jvmArguments.mkString(" ")}")

  // `run` and `build` keep the default daemon unless this project asks for a daemon of its own.
  private def daemonArgument: List[String] = jvmArgsArgument(daemonJvmArguments)

  def test(commandLineIncludeTestNames: Seq[String]): TestResultsRetriever =
    // With ZIO Test on Scala.js and Scala Native, I get:
    //  The Daemon will expire immediately since the JVM garbage collector is thrashing.
    //  The currently configured max heap space is '512 MiB' and the configured max metaspace is '384 MiB'.
    // Settings from ~/.gradle/gradle.properties do not have effect when using GradleRunner,
    // and anyway, I need to bump the memory for running on the GitHub CI...
    val javaArgument: Seq[String] = jvmArgsArgument("-Xmx16g" +: daemonJvmArguments) // "-XX:MaxMetaspaceSize=512m -XX:+HeapDumpOnOutOfMemoryError"

    val testsArgument: List[String] =
      if commandLineIncludeTestNames.isEmpty
      then List.empty
      else List("--tests", commandLineIncludeTestNames.mkString("\"", ", ", "\""))

    val testOutput: String = gradleRunner
      .withArguments((javaArgument ++ List("clean", "test", "-i") ++ testsArgument).asJava)
      .forwardOutput
      .buildAndFail
      .getOutput

    TestResultsRetriever(projectDir)

  def run: String = gradleRunner
    .withArguments((daemonArgument :+ "run").asJava)
    .build
    .getOutput

  def build(arguments: String*): String = gradleRunner
    .withArguments((daemonArgument ++ arguments).asJava)
    .forwardOutput
    .build
    .getOutput

object TestProject:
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
