package org.podval.tools.build

import org.scalatest.flatspec.AnyFlatSpec
import org.scalatest.matchers.should.Matchers
import java.io.File

class ScalaLibraryEqualityTest extends AnyFlatSpec, Matchers:
  "Scala 3.7 libraries" should "differ when only the Scala 2 version differs" in:
    val first: ScalaLibrary = ScalaLibrary.fromClasspath(
      "first",
      Seq(File("scala3-library_3-3.7.4.jar"), File("scala-library-2.13.16.jar"))
    )
    val second: ScalaLibrary = ScalaLibrary.fromClasspath(
      "second",
      Seq(File("scala3-library_3-3.7.4.jar"), File("scala-library-2.13.18.jar"))
    )
    first.scalaVersion shouldBe second.scalaVersion
    first should not be second
