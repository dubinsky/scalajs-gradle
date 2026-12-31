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
    def name(target: BuildTarget, triple: String, isTest: Boolean = false): String =
      ScalaNativeLinkTask.outputFileName("demo", "debug", target, isTest, triple)

    name(BuildTarget.Application, "x86_64-unknown-linux-gnu") shouldBe "demo-debug"
    name(BuildTarget.Application, "x86_64-pc-windows-gnu") shouldBe "demo-debug.exe"
    name(BuildTarget.Application, "x86_64-unknown-linux-gnu", isTest = true) shouldBe "demo-debug-test"

    name(BuildTarget.LibraryDynamic, "x86_64-unknown-linux-gnu") shouldBe "libdemo-debug.so"
    name(BuildTarget.LibraryDynamic, "arm64-apple-macosx15.0.0") shouldBe "libdemo-debug.dylib"
    name(BuildTarget.LibraryDynamic, "arm64-apple-ios18.0-macabi") shouldBe "libdemo-debug.dylib"
    name(BuildTarget.LibraryStatic, "arm64-apple-ios18.0-macabi") shouldBe "libdemo-debug.a"
    name(BuildTarget.LibraryDynamic, "arm64-apple-ios18.0") shouldBe "libdemo-debug.so"
    name(BuildTarget.LibraryDynamic, "arm64-apple-tvos18.0") shouldBe "libdemo-debug.so"
    name(BuildTarget.LibraryDynamic, "arm64-apple-watchos11.0") shouldBe "libdemo-debug.so"
    name(BuildTarget.LibraryDynamic, "arm64-apple-xros2.0") shouldBe "libdemo-debug.so"
    name(BuildTarget.LibraryDynamic, "arm64-apple-visionos2.0") shouldBe "libdemo-debug.so"
    name(BuildTarget.LibraryStatic, "arm64-apple-tvos18.0") shouldBe "libdemo-debug.a"
    name(BuildTarget.LibraryStatic, "arm64-apple-watchos11.0") shouldBe "libdemo-debug.a"
    name(BuildTarget.LibraryDynamic, "x86_64-pc-windows-gnu") shouldBe "demo-debug.dll"
    name(BuildTarget.LibraryDynamic, "x86_64-unknown-linux-gnu", isTest = true) shouldBe "libdemo-debug-test.so"

    name(BuildTarget.LibraryStatic, "x86_64-unknown-linux-gnu") shouldBe "libdemo-debug.a"
    name(BuildTarget.LibraryStatic, "arm64-apple-macosx15.0.0") shouldBe "libdemo-debug.a"
    name(BuildTarget.LibraryStatic, "x86_64-pc-windows-gnu") shouldBe "demo-debug.lib"
    name(BuildTarget.LibraryStatic, "x86_64-unknown-linux-gnu", isTest = true) shouldBe "libdemo-debug-test.a"
