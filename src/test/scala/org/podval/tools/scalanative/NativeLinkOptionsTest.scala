package org.podval.tools.scalanative

import org.scalatest.flatspec.AnyFlatSpec
import org.scalatest.matchers.should.Matchers

class NativeLinkOptionsTest extends AnyFlatSpec, Matchers:
  "BuildTarget" should "use application, library-dynamic, and library-static" in:
    BuildTarget.Application.name shouldBe "application"
    BuildTarget.LibraryDynamic.name shouldBe "library-dynamic"
    BuildTarget.LibraryStatic.name shouldBe "library-static"
    BuildTarget.default shouldBe BuildTarget.Application

  "Sanitizer" should "use none, address, thread, and undefined" in:
    Sanitizer.None.name shouldBe "none"
    Sanitizer.Address.name shouldBe "address"
    Sanitizer.Thread.name shouldBe "thread"
    Sanitizer.Undefined.name shouldBe "undefined"
    Sanitizer.default shouldBe Sanitizer.None

  "Optimize" should "default to true" in:
    ScalaNativeOptions.optimize.default shouldBe true

  "SourceLevelDebugging" should "default to false" in:
    ScalaNativeOptions.sourceLevelDebugging.default shouldBe false

  "outputFileName" should "follow Scala Native artifact names" in:
    def name(target: BuildTarget, os: String, isTest: Boolean = false): String =
      ScalaNativeLinkTask.outputFileName("demo", "debug", target, isTest, os)

    name(BuildTarget.Application, "Linux") shouldBe "demo-debug"
    name(BuildTarget.Application, "Windows 11") shouldBe "demo-debug.exe"
    name(BuildTarget.Application, "Linux", isTest = true) shouldBe "demo-debug-test"

    name(BuildTarget.LibraryDynamic, "Linux") shouldBe "libdemo-debug.so"
    name(BuildTarget.LibraryDynamic, "Mac OS X") shouldBe "libdemo-debug.dylib"
    name(BuildTarget.LibraryDynamic, "Windows 10") shouldBe "demo-debug.dll"
    name(BuildTarget.LibraryDynamic, "Linux", isTest = true) shouldBe "libdemo-debug-test.so"

    name(BuildTarget.LibraryStatic, "Linux") shouldBe "libdemo-debug.a"
    name(BuildTarget.LibraryStatic, "Mac OS X") shouldBe "libdemo-debug.a"
    name(BuildTarget.LibraryStatic, "Windows 10") shouldBe "demo-debug.lib"
    name(BuildTarget.LibraryStatic, "Linux", isTest = true) shouldBe "libdemo-debug-test.a"
