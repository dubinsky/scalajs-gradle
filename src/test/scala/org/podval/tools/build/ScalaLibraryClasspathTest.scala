package org.podval.tools.build

import org.scalatest.flatspec.AnyFlatSpec
import org.scalatest.matchers.should.Matchers
import java.io.File

class ScalaLibraryClasspathTest extends AnyFlatSpec, Matchers:
  "ambient lookup" should "select Scala 3.10.1 when a 2.13 library is listed first" in:
    val library: ScalaLibrary = ambient(
      "scala-library-2.13.18.jar",
      "scala-library-3.10.1.jar",
      "scala3-library_3-3.10.1.jar"
    )
    library.toString shouldBe "Scala3WithScala3Library(3.10.1)"

  it should "select Scala 3.10.1 when the 2.13 library is listed last" in:
    val library: ScalaLibrary = ambient(
      "scala3-library_3-3.10.1.jar",
      "scala-library-3.10.1.jar",
      "scala-library-2.13.18.jar"
    )
    library.toString shouldBe "Scala3WithScala3Library(3.10.1)"

  it should "prefer the highest Scala 3.8+ library when Native tools add 3.1.3" in:
    val first: ScalaLibrary = ambient(
      "scala3-library_3-3.1.3.jar",
      "scala-library-2.13.8.jar",
      "scala3-library_3-3.10.1.jar",
      "scala-library-3.10.1.jar"
    )
    val second: ScalaLibrary = ambient(
      "scala3-library_3-3.10.1.jar",
      "scala-library-3.10.1.jar",
      "scala3-library_3-3.1.3.jar",
      "scala-library-2.13.8.jar"
    )
    first.toString shouldBe "Scala3WithScala3Library(3.10.1)"
    second.toString shouldBe "Scala3WithScala3Library(3.10.1)"

  it should "fail when scala-library is a different Scala 3 version" in:
    val error: IllegalArgumentException = intercept[IllegalArgumentException]:
      ambient(
        "scala3-library_3-3.10.1.jar",
        "scala-library-3.9.0.jar"
      )
    error.getMessage should include("3.9.0")
    error.getMessage should include("3.10.1")

  "a resolved Scala 3.7 classpath" should "keep the current Scala 2 library lookup" in:
    val library: ScalaLibrary = ScalaLibrary.fromClasspath(
      source = "resolved",
      classPath = files(
        "scala3-library_3-3.7.4.jar",
        "scala-library-2.13.16.jar"
      )
    )
    library.toString shouldBe "Scala3WithScala2Library(3.7.4, 2.13.16)"

  "runtime verification lookup" should "keep the current first-match rule" in:
    // Current verification lookup takes the first scala-library match.
    an[IllegalArgumentException] should be thrownBy ScalaLibrary.fromClasspath(
      source = "runtime",
      classPath = files(
        "scala-library-2.13.18.jar",
        "scala3-library_3-3.10.1.jar",
        "scala-library-3.10.1.jar"
      )
    )

  private def ambient(names: String*): ScalaLibrary =
    ScalaLibrary.fromClasspath("ambient", files(names*), ambient = true)

  private def files(names: String*): Seq[File] = names.map(File(_))
