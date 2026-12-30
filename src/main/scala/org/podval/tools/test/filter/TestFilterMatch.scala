package org.podval.tools.test.filter

enum TestFilterMatch derives CanEqual:
  case Suite
  case Tests(testNames: Set[String], testWildcards: Set[String])

  def isEmpty: Boolean = this match
    case Suite => false
    case Tests(testNames, testWildcards) => testNames.isEmpty && testWildcards.isEmpty

  def intersect(other: TestFilterMatch): TestFilterMatch = (this, other) match
    case (Suite, _) => other
    case (_, Suite) => this
    case (left: Tests, right: Tests) =>
      // sbt ORs selectors. A wildcard is a "contains" check. Keep an exact name when it
      // satisfies the other side, and keep a wildcard only when it contains one of the
      // other side's wildcards (it is that specific, or more). Two wildcards that do not
      // contain each other cannot be expressed as an AND, so they contribute nothing.
      def namesMatching(names: Set[String], wildcards: Set[String]): Set[String] =
        names.filter(name => wildcards.exists(name.contains))

      def narrowed(wildcards: Set[String], by: Set[String]): Set[String] =
        wildcards.filter(wildcard => by.exists(wildcard.contains))

      Tests(
        testNames = left.testNames.intersect(right.testNames) ++
          namesMatching(left.testNames, right.testWildcards) ++
          namesMatching(right.testNames, left.testWildcards),
        testWildcards = narrowed(left.testWildcards, right.testWildcards) ++
          narrowed(right.testWildcards, left.testWildcards)
      )
