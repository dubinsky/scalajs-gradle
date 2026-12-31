package org.podval.tools.test.filter

import org.scalatest.flatspec.AnyFlatSpec
import org.scalatest.matchers.should.Matchers
import org.scalatest.prop.{TableDrivenPropertyChecks, TableFor3, TableFor4}

class TestFilterTest extends AnyFlatSpec, TableDrivenPropertyChecks, Matchers:
  it should "work with empty patterns" in :
    TestFilter(Set.empty, Set.empty, Set.empty).matchClass("anything").nonEmpty shouldBe true

  it should "work with multiple patterns" in :
    val data: TableFor4[String, String, String, Boolean] = Table(
      ("pattern1", "pattern2", "className", "expected"),
      ("FooTest*", "FooTest", "FooTest", true),
      ("FooTest*", "BarTest*", "FooTest", false),
      ("FooTest*", "BarTest*", "FooBarTest", false),
      ("org.gradle.FooTest*", "org.gradle.BarTest*", "org.gradle.FooTest", false),
      ("org.gradle.FooTest*", "*org.gradle.BarTest*", "org.gradle.FooTest", false),
      ("org.gradle.FooTest*", "*org.gradle.FooTest*", "org.gradle.FooTest", true)
    )

    forAll(data): (pattern1: String, pattern2: String, className: String, expected: Boolean) =>
      TestFilter(Set(pattern1), Set.empty, Set(pattern2)).matchClass(className).nonEmpty shouldBe expected

  it should "exclude only classes matching leading-wildcard exclusions" in:
    val filter = TestFilter(Set.empty, Set("*SlowTest"), Set.empty)
    filter.matchClass("org.example.SlowTest") shouldBe None
    filter.matchClass("org.example.VerySlowTest") shouldBe None
    filter.matchClass("org.example.FastTest") shouldBe Some(TestFilterMatch.Suite)

  it should "leave a method-only exclude unmatched and drop a class named by a method exclude" in:
    // A method pattern needs a class name. *canDoSomethingSpecific is a class glob, so the exclude drops no class here.
    val methodOnly: TestFilter = TestFilter(Set.empty, Set("*canDoSomethingSpecific"), Set.empty)
    methodOnly.matchClass("org.example.FooTest") shouldBe Some(TestFilterMatch.Suite)
    TestFilterPattern("*canDoSomethingSpecific").matchClass("org.example.FooTest") shouldBe None
    TestFilterPattern("*UiCheck").matchClass("org.example.SomeTest") shouldBe None

    // Excluding one method drops the whole class. The sbt interface cannot exclude a single test case.
    val methodExclude: TestFilter = TestFilter(Set.empty, Set("org.example.FooTest.slow"), Set.empty)
    methodExclude.matchClass("org.example.FooTest") shouldBe None
    methodExclude.matchClass("org.example.BarTest") shouldBe Some(TestFilterMatch.Suite)

  it should "treat a trailing method wildcard as a substring" in:
    TestFilter(Set("org.podval.tools.test.SomeTestClass.succ*"), Set.empty, Set.empty)
      .matchClass("org.podval.tools.test.SomeTestClass") shouldBe
      Some(TestFilterMatch.Tests(Set.empty, Set("succ")))
    // sbt TestWildcardSelector selects a name that contains the string, including one that does not start with it.
    "asuccess".contains("succ") shouldBe true
    "asuccess".startsWith("succ") shouldBe false

  it should "calculate included methods" in:
    val data: TableFor3[String, String, Option[TestFilterMatch]] = Table(
      ("input", "className", "match"),

      // all tests in a package
      ("some.package.*", "some.package.Foo", Some(TestFilterMatch.Suite)),
      ("some.package*", "some.package.Foo", Some(TestFilterMatch.Suite)),
      ("some.package*", "some.package.sub.Foo", Some(TestFilterMatch.Suite)),
      ("some.package*", "some.package1.Foo", Some(TestFilterMatch.Suite)),
      ("some.package*", "some.other.package.Foo", None),

      // all tests in some class
      ("SomeClass", "SomeClass", Some(TestFilterMatch.Suite)),
      ("some.package.SomeClass", "some.package.SomeClass", Some(TestFilterMatch.Suite)),

      // all tests in some class in any package
      ("SomeClass", "any.package.SomeClass", Some(TestFilterMatch.Suite)),
      ("*.SomeClass", "any.package.SomeClass", Some(TestFilterMatch.Suite)),
      ("*.SomeClass", "any.package.OtherClass", None),

      // include all integration tests
      ("*IntegTest", "XIntegTest", Some(TestFilterMatch.Suite)),
      ("*IntegTest", "UnitTest", None),

      // method in a package
      ("some.package*.someMethod", "some.package.Foo", Some(TestFilterMatch.Tests(Set("someMethod"), Set.empty))),
      ("some.package*.some*", "some.package.Foo", Some(TestFilterMatch.Tests(Set.empty, Set("some")))),

      // single specified test in some class
      ("SomeClass.someMethod", "SomeClass", Some(TestFilterMatch.Tests(Set("someMethod"), Set.empty))),
      ("some.package.SomeClass.someMethod", "some.package.SomeClass", Some(TestFilterMatch.Tests(Set("someMethod"), Set.empty))),
      ("*SomeClass.someMethod", "SomeClass", Some(TestFilterMatch.Tests(Set("someMethod"), Set.empty))),

      // single specified test in some class in any package
      ("SomeClass.someMethod", "any.package.SomeClass", Some(TestFilterMatch.Tests(Set("someMethod"), Set.empty))),
      ("*.SomeClass.someMethod", "any.package.SomeClass", Some(TestFilterMatch.Tests(Set("someMethod"), Set.empty))),

      // specified tests in some class
      ("SomeClass.*someMethod*", "SomeClass", Some(TestFilterMatch.Tests(Set.empty, Set("someMethod")))),

      // method name containing spaces
      ("org.gradle.SomeTestClass.some method containing spaces", "org.gradle.SomeTestClass", Some(TestFilterMatch.Tests(Set("some method containing spaces"), Set.empty))),
    )

    forAll(data): (input, className, expected) =>
      TestFilter(Set(input), Set.empty, Set.empty).matchClass(className) shouldBe expected

  it should "intersect build-script and command-line method filters" in:
    val data: TableFor4[String, String, String, Option[TestFilterMatch]] = Table(
      ("include", "commandLine", "className", "match"),
      ("SomeClass.*some*", "SomeClass.someMethod", "SomeClass", Some(TestFilterMatch.Tests(Set("someMethod"), Set.empty))),
      ("SomeClass.someMethod", "SomeClass.*some*", "SomeClass", Some(TestFilterMatch.Tests(Set("someMethod"), Set.empty))),
      ("SomeClass.*someMethod*", "SomeClass.some*", "SomeClass", Some(TestFilterMatch.Tests(Set.empty, Set("someMethod")))),
      ("SomeClass.some*", "SomeClass.*someMethod*", "SomeClass", Some(TestFilterMatch.Tests(Set.empty, Set("someMethod")))),
      ("SomeClass.someMethod", "SomeClass.someMethod", "SomeClass", Some(TestFilterMatch.Tests(Set("someMethod"), Set.empty))),
      ("SomeClass.someMethod", "SomeClass.otherMethod", "SomeClass", None),
      ("SomeClass.*foo*", "SomeClass.*bar*", "SomeClass", None)
    )

    forAll(data): (include: String, commandLine: String, className: String, expected: Option[TestFilterMatch]) =>
      TestFilter(Set(include), Set.empty, Set(commandLine)).matchClass(className) shouldBe expected
