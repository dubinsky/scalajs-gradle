package org.podval.tools.test.filter

import org.podval.tools.util.Strings
import java.util.regex.Pattern

// Matches class and method selectors from Gradle's test filter patterns (`--tests`,
// `includeTestsMatching`, `excludeTestsMatching`).
// Unlike Gradle's `ClassTestSelectionMatcher` (which only pre-filters class prefixes and leaves
// wildcard matching to a second pass inside the JVM test worker), sbt test frameworks receive only
// selected classes and method selectors, so class-level wildcards must be matched fully here.
final class TestFilterPattern(pattern: String):
  override def toString: String = pattern

  private val parsed: Option[(String, Option[String], Boolean)] =
    TestFilterPattern.parse(pattern)

  private val classMatcher: Option[TestFilterPattern.ClassMatcher] =
    parsed.map((classPattern, _, hasClassSegment) =>
      TestFilterPattern.ClassMatcher(classPattern, hasClassSegment)
    )

  private val methodMatch: Option[TestFilterPatternMatch] =
    parsed.flatMap((_, method, _) => TestFilterPatternMatch.forMethod(method))

  def matchClass(className: String): Option[TestFilterPatternMatch] =
    if className.isEmpty then None
    else
      for
        matcher <- classMatcher
        if matcher.matches(className)
        result <- methodMatch
      yield result

object TestFilterPattern:
  private def isUpperCase(string: String): Boolean =
    string.nonEmpty && Character.isUpperCase(string.head)

  private def isClassSegment(segment: String): Boolean =
    isUpperCase(segment) ||
    (segment.startsWith("*") && segment.dropWhile(_ == '*').headOption.exists(Character.isUpperCase))

  private def globToRegex(glob: String): Pattern =
    val regex: String = glob
      .split("\\*", -1)
      .map(part => if part.isEmpty then "" else Pattern.quote(part))
      .mkString(".*")
    Pattern.compile(regex)

  // Splits `pattern` into `(classPattern, methodPattern, hasClassSegment)`.
  private def parse(pattern: String): Option[(String, Option[String], Boolean)] =
    if pattern.isEmpty then None else
      val bracket: Int = pattern.indexOf('[')
      val pieces: Seq[String] =
        if bracket < 0 then pattern.split("\\.", -1).toSeq
        else
          val headPieces: Seq[String] = pattern.substring(0, bracket).split("\\.", -1).toSeq
          val tail: String = pattern.substring(bracket)
          headPieces.init :+ (headPieces.last + tail)

      val classSegmentIndex: Int = pieces.indexWhere(isClassSegment)
      if classSegmentIndex >= 0 then
        // Once a capitalized class segment appears before a dot, keep the entire remainder as the method
        // pattern so capitalized Scala test names and test names containing dots are preserved.
        val classPattern: String = pieces.take(classSegmentIndex + 1).mkString(".")
        if classSegmentIndex < pieces.length - 1 then
          val method: String = pieces.drop(classSegmentIndex + 1).mkString(".")
          if method.isEmpty then None
          else Some((classPattern, Some(method), true))
        else
          Some((classPattern, None, true))
      else
        val hasMethod: Boolean =
          pieces.length >= 2 &&
          pieces.last.nonEmpty &&
          !isUpperCase(pieces.last) &&
          pieces.init.exists(_.contains('*'))
        if hasMethod then
          Some((pieces.init.mkString("."), Some(pieces.last), false))
        else
          Some((pattern, None, false))

  private final class ClassMatcher(classPattern: String, hasClassSegment: Boolean):
    private val simpleName: Boolean = !classPattern.contains('.') && isUpperCase(classPattern)

    private val isPackagePrefix: Boolean =
      !hasClassSegment &&
      !classPattern.contains('*') &&
      classPattern.nonEmpty &&
      !classPattern.startsWith(".") &&
      !classPattern.endsWith(".") &&
      !classPattern.contains("..")

    // A pattern element that contains '$' also matches the name before that '$'.
    // Enclosing$Nested matches Enclosing. Enclosing does not match Enclosing$Nested.
    private val patterns: Seq[Pattern] =
      val exact: Pattern = globToRegex(classPattern)
      val lastDot: Int = classPattern.lastIndexOf('.')
      val lastSegment: String = if lastDot < 0 then classPattern else classPattern.substring(lastDot + 1)
      val dollar: Int = lastSegment.indexOf('$')
      if dollar > 0 then
        val prefix: String = if lastDot < 0 then "" else classPattern.substring(0, lastDot + 1)
        val enclosing: String = prefix + lastSegment.substring(0, dollar)
        Seq(exact, globToRegex(enclosing))
      else
        Seq(exact)

    def matches(className: String): Boolean =
      if isPackagePrefix then
        className == classPattern || className.startsWith(s"$classPattern.")
      else
        val target: String =
          if !simpleName then className
          else Strings.split(className, '.')._2.filterNot(_.isEmpty).getOrElse(className)
        patterns.exists(_.matcher(target).matches())
