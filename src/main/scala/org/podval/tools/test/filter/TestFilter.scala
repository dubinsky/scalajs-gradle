package org.podval.tools.test.filter

// An empty include set matches everything.
// The sbt test interface cannot exclude one test case, and this plugin does not know the test-case names.
// An exclude pattern that matches a class drops that class, including a pattern that names one method.
// A method pattern needs a class name. *canDoSomethingSpecific is a class glob, so it does not select a method.
final class TestFilter(
  includes: TestFilterPatterns,
  excludes: TestFilterPatterns,
  commandLineIncludes: TestFilterPatterns
):
  def matchClass(className: String): Option[TestFilterMatch] =
    // Any exclusion of even one method excludes the class
    //   excludes.exists(pattern => pattern.patternMatches(pattern.determineTargetClassName(className)))
    val excluded: Boolean = !excludes.isEmpty && excludes          .matchClass(className).isDefined
    if excluded then None else
      for
        included           : TestFilterMatch <- includes           .matchClass(className)
        commandLineIncluded: TestFilterMatch <- commandLineIncludes.matchClass(className)
        intersection: TestFilterMatch = included.intersect(commandLineIncluded)
        if !intersection.isEmpty
      yield intersection

object TestFilter:
  def apply(
    includes: Set[String],
    excludes: Set[String],
    commandLineIncludes: Set[String]
  ): TestFilter =
    def toPatterns(strings: Set[String]): TestFilterPatterns = TestFilterPatterns(strings.map(TestFilterPattern(_)))
    new TestFilter(
      includes = toPatterns(includes),
      excludes = toPatterns(excludes),
      commandLineIncludes = toPatterns(commandLineIncludes)
    )
