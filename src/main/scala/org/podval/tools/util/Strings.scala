package org.podval.tools.util

object Strings:
  def split(what: String, on: Char): (String, Option[String]) = what.lastIndexOf(on) match
    case -1 => (what, None)
    case index => (what.substring(0, index), Some(what.substring(index+1)))

  def dropPrefixIfPresent(string: String, prefix: String): String = detectPrefix(string, prefix)
    .getOrElse(string)

  def dropPrefix(string: String, prefix: String): String = detectPrefix(string, prefix)
    .getOrElse(throw IllegalArgumentException(s"String '$string' doesn't start with '$prefix'"))

  def detectPrefix(string: String, prefix: String): Option[String] =
    if string.startsWith(prefix) then Some(string.substring(prefix.length)) else None

  def prefix(prefix: String, what: Option[String]): String = what.fold("")(prefix + _)

  def toString[T](strings: Iterable[T], f: T => String): String = strings.map(f).mkString(", ")

  def toString(strings: Seq[String]): String = strings.mkString("", "\n", "\n")

  def splice(
    in: Seq[String],
    boundary: String,
    patch: Seq[String]
  ): Seq[String] =
    in.takeWhile(_ != boundary) ++
    Seq(boundary) ++
    patch ++
    in.dropWhile(_ != boundary).tail.dropWhile(_ != boundary)

  // Splits a command-line string into tokens, respecting single/double quotes.
  // Outside single quotes, a backslash escapes only a quote or whitespace so Windows paths keep their separators.
  def splitCommandLine(value: String): Seq[String] =
    @scala.annotation.tailrec
    def loop(
      rest: List[Char],
      quote: Option[Char],
      current: Option[StringBuilder],
      acc: List[String]
    ): List[String] = rest match
      case Nil =>
        if quote.isDefined then
          throw IllegalArgumentException(s"Unbalanced quote in arguments: $value")
        current.fold(acc)(sb => sb.toString :: acc).reverse
      case '\\' :: next :: tail if quote != Some('\'') && (next == '\'' || next == '"' || next.isWhitespace) =>
        val sb = current.getOrElse(new StringBuilder)
        sb.append(next)
        loop(tail, quote, Some(sb), acc)
      case ch :: tail if quote.contains(ch) =>
        loop(tail, None, Some(current.getOrElse(new StringBuilder)), acc)
      case ch :: tail if quote.isEmpty && (ch == '\'' || ch == '"') =>
        loop(tail, Some(ch), Some(current.getOrElse(new StringBuilder)), acc)
      case ch :: tail if quote.isEmpty && ch.isWhitespace =>
        val nextAcc = current.fold(acc)(sb => sb.toString :: acc)
        loop(tail, None, None, nextAcc)
      case ch :: tail =>
        val sb = current.getOrElse(new StringBuilder)
        sb.append(ch)
        loop(tail, quote, Some(sb), acc)

    loop(value.toList, quote = None, current = None, acc = Nil)
