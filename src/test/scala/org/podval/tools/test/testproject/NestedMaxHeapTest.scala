package org.podval.tools.test.testproject

import org.scalatest.flatspec.AnyFlatSpec
import org.scalatest.matchers.should.Matchers

class NestedMaxHeapTest extends AnyFlatSpec, Matchers:
  // A Gradle run that checks build.gradle forwarding sets this. CI and the desktop leave it unset.
  private val expectedEnvironment: String = "ORG_PODVAL_TOOLS_TEST_NESTED_MAX_HEAP_EXPECTED"

  private val defaultArguments: Seq[String] = Seq("-Xmx2g", "-XX:MaxMetaspaceSize=512m")

  "an unset heap" should "pass 2g and 512m metaspace" in:
    TestProject.nestedJvmArguments(
      daemonJvmArguments = Seq("-Dorg.podval.tools.test.daemon=example"),
      property = None,
      environment = None
    ) shouldBe defaultArguments ++ Seq("-Dorg.podval.tools.test.daemon=example")

    TestProject.gradleJvmArgsOption(Seq.empty) shouldBe List.empty[String]
    TestProject.gradleJvmArgsOption(defaultArguments) shouldBe
      List("-Dorg.gradle.jvmargs=-Xmx2g -XX:MaxMetaspaceSize=512m")

  "the Gradle property" should "win over the environment variable" in:
    TestProject.nestedJvmArguments(
      daemonJvmArguments = Seq("-Dorg.podval.tools.test.daemon=native"),
      property = Some("8g"),
      environment = Some("4g")
    ) shouldBe Seq("-Xmx8g", "-XX:MaxMetaspaceSize=512m", "-Dorg.podval.tools.test.daemon=native")

  "a blank property" should "fall through to the environment variable" in:
    TestProject.nestedJvmArguments(
      daemonJvmArguments = Seq.empty,
      property = Some("  "),
      environment = Some("-Xmx4g")
    ) shouldBe Seq("-Xmx4g", "-XX:MaxMetaspaceSize=512m")

    TestProject.nestedMaxHeapSize(Some(""), Some("")) shouldBe None

  "a heap value" should "accept one -Xmx size" in:
    TestProject.normalizeMaxHeap("-Xmx8g") shouldBe "8g"
    TestProject.normalizeMaxHeap("4g") shouldBe "4g"

  "a heap value with whitespace" should "be rejected" in:
    an [IllegalArgumentException] should be thrownBy TestProject.normalizeMaxHeap("8 g")
    an [IllegalArgumentException] should be thrownBy TestProject.nestedMaxHeapSize(Some("-Xmx"), None)

  "the test JVM" should "receive the heap size a Gradle run asks to check" in:
    val expected: Option[String] =
      Option(System.getenv(expectedEnvironment)).map(_.trim).filter(_.nonEmpty)
    expected.foreach { value =>
      Option(System.getProperty(TestProject.nestedMaxHeapProperty)) shouldBe Some(value)
    }
