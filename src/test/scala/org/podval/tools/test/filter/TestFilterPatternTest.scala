package org.podval.tools.test.filter

import org.scalatest.flatspec.AnyFlatSpec
import org.scalatest.matchers.should.Matchers
import org.scalatest.prop.{TableDrivenPropertyChecks, TableFor3}
import TestFilterPatternMatch.*

// Based on org.gradle.api.internal.tasks.testing.filter.TestSelectionMatcherTest
//   see https://raw.githubusercontent.com/gradle/gradle/master/subprojects/testing-base/src/test/groovy/org/gradle/api/internal/tasks/testing/filter/TestSelectionMatcherTest.groovy
// Note that the wildcard '*' has no special understanding of the '.' package separator.
// It’s purely text based. So --tests *.SomeTestClass will match any package, regardless of its 'depth'.
class TestFilterPatternTest extends AnyFlatSpec, TableDrivenPropertyChecks, Matchers:
  it should "calculate included methods" in:
    val data: TableFor3[String, String, Option[TestFilterPatternMatch]] = Table(
      ("input", "className", "match"),

      // all tests in a package
      ("some.package.*", "some.package.Foo", Some(Suite)),
      ("some.package*", "some.package.Foo", Some(Suite)),
      ("some.package*", "some.package.sub.Foo", Some(Suite)),
      ("some.package*", "some.package1.Foo", Some(Suite)),
      ("some.package*", "some.other.package.Foo", None),

      // all tests in some class
      ("SomeClass", "SomeClass", Some(Suite)),
      ("some.package.SomeClass", "some.package.SomeClass", Some(Suite)),

      // all tests in some class in any package
      ("SomeClass", "any.package.SomeClass", Some(Suite)),
      ("*.SomeClass", "any.package.SomeClass", Some(Suite)),
      ("*.SomeClass", "any.package.OtherClass", None),

      // include all integration tests
      ("*IntegTest", "XIntegTest", Some(Suite)),
      ("*IntegTest", "org.example.XIntegTest", Some(Suite)),
      ("*IntegTest", "org.example.UnitTest", None),
      ("org.foo.*IntegTest", "org.foo.XIntegTest", Some(Suite)),
      ("org.foo.*IntegTest", "org.foo.UnitTest", None),

      // method in a package
      ("some.package*.someMethod", "some.package.Foo", Some(TestName("someMethod"))),
      ("some.package*.some*", "some.package.Foo", Some(TestWildcard("some"))),

      // single specified test in some class
      ("SomeClass.someMethod", "SomeClass", Some(TestName("someMethod"))),
      ("some.package.SomeClass.someMethod", "some.package.SomeClass", Some(TestName("someMethod"))),
      ("*SomeClass.someMethod", "SomeClass", Some(TestName("someMethod"))),
      ("*SomeClass.someMethod", "OtherClass", None),

      // single specified test in some class in any package
      ("SomeClass.someMethod", "any.package.SomeClass", Some(TestName("someMethod"))),
      ("*.SomeClass.someMethod", "any.package.SomeClass", Some(TestName("someMethod"))),
      ("*.SomeClass.someMethod", "any.package.OtherClass", None),

      // specified tests in some class
      ("SomeClass.*someMethod*", "SomeClass", Some(TestWildcard("someMethod"))),

      // mid-pattern method wildcards and multi-star wildcards fall back to Suite
      ("SomeClass.foo*bar", "SomeClass", Some(Suite)),
      ("SomeClass.*foo*bar*", "SomeClass", Some(Suite)),
      ("SomeClass.**", "SomeClass", Some(Suite)),
      ("SomeClass.***", "SomeClass", Some(Suite)),

      // empty class or pattern
      ("SomeClass", "", None),
      ("", "SomeClass", None),

      // method name containing spaces
      ("org.gradle.SomeClass.some method containing spaces", "org.gradle.SomeClass", Some(TestName("some method containing spaces"))),

      // capitalized Scala test names
      ("org.example.MySpec.Adds two numbers", "org.example.MySpec", Some(TestName("Adds two numbers"))),
      ("MySpec.Adds two numbers", "org.example.MySpec", Some(TestName("Adds two numbers"))),
      ("*.MySpec.Adds two numbers", "org.example.MySpec", Some(TestName("Adds two numbers"))),
      ("*.MySpec.Adds two numbers", "org.example.OtherSpec", None),
      ("org.example.MySpec.Adds*", "org.example.MySpec", Some(TestWildcard("Adds"))),
      ("org.example.MySpec.Adds two numbers", "org.example.OtherSpec", None),

      // test names containing dots
      ("org.example.MySpec.handles v1.2", "org.example.MySpec", Some(TestName("handles v1.2"))),
      ("org.example.MySpec.Handles v1.2", "org.example.MySpec", Some(TestName("Handles v1.2"))),
      ("MySpec.handles v1.2", "org.example.MySpec", Some(TestName("handles v1.2"))),
      ("*.MySpec.handles v1.2", "org.example.MySpec", Some(TestName("handles v1.2"))),
      ("org.example.MySpec.handles v1.2*", "org.example.MySpec", Some(TestWildcard("handles v1.2"))),
      ("org.example.MySpec.*v1.2*", "org.example.MySpec", Some(TestWildcard("v1.2"))),
      ("org.example.MySpec.handles v1.2", "org.example.OtherSpec", None)
    )

    forAll(data): (input, className, expected) =>
      TestFilterPattern(input).matchClass(className) shouldBe expected

  it should "handle empty method names safely" in:
    TestFilterPatternMatch.forMethod(Some("")) shouldBe None
    TestFilterPatternMatch.forMethod(Some("**")) shouldBe Some(Suite)
    TestFilterPatternMatch.forMethod(Some("foo*bar")) shouldBe Some(Suite)
