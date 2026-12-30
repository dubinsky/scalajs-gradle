package org.podval.tools.test.filter

final class TestFilterPatterns(patterns: Set[TestFilterPattern]):
  def isEmpty: Boolean = patterns.isEmpty

  def matchClass(className: String): Option[TestFilterMatch] =
    if patterns.isEmpty then Some(TestFilterMatch.Suite) else
      val result: Set[TestFilterPatternMatch] = patterns.flatMap(_.matchClass(className))
      if result.isEmpty then None else
        if result.contains(TestFilterPatternMatch.Suite)
        then Some(TestFilterMatch.Suite)
        else Some(TestFilterMatch.Tests(
          testNames     = for case TestFilterPatternMatch.TestName    (testName    ) <- result yield testName,
          testWildcards = for case TestFilterPatternMatch.TestWildcard(testWildcard) <- result yield testWildcard
        ))
