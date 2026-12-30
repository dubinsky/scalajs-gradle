package org.podval.tools.test.filter

enum TestFilterPatternMatch derives CanEqual:
  case Suite
  case TestName    (testName    : String)
  case TestWildcard(testWildcard: String)

object TestFilterPatternMatch:
  def forMethod(method: Option[String]): Option[TestFilterPatternMatch] = method match
    case None => Some(Suite)
    case Some(method) =>
      if method.isEmpty then None
      else if !method.contains('*') then Some(TestName(method))
      else
        val trimmed: String = method.dropWhile(_ == '*').reverse.dropWhile(_ == '*').reverse
        if trimmed.isEmpty || trimmed.contains('*') then Some(Suite) // wildcard is not expressible using Selectors
        else Some(TestWildcard(trimmed))
