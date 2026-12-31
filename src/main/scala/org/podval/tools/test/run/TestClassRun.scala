package org.podval.tools.test.run

import org.gradle.api.internal.tasks.testing.TestDefinition
import org.gradle.api.internal.tasks.testing.filter.TestSelectionMatcher
import org.podval.tools.build.TestFramework
import org.podval.tools.util.Scala212Collections.arrayConcat
import sbt.testing.{AnnotatedFingerprint, Fingerprint, SubclassFingerprint}

final class TestClassRun(
  val framework: TestFramework.Loaded,
  val className: String,
  val fingerprint: Fingerprint,
  val explicitlySpecified: Boolean,
  val testNames: Array[String],
  val testWildcards: Array[String]
) extends TestDefinition:
  override def getId: String = className
  override def getDisplayName: String = s"test class $className"
  override def matches(matcher: TestSelectionMatcher): Boolean = matcher.mayIncludeClass(getId)

object TestClassRun:
  private val fieldCount: Int = 9

  private def writeBoolean(boolean: Boolean): String = boolean.toString
  private def readBoolean(string: String): Boolean = string == "true"

  // Length-prefixed so a test name may contain any characters, including an empty name.
  private def writeField(value: String): String = s"${value.length}:$value"

  private def writeFields(array: Array[String]): String =
    var result: String = ""
    var i: Int = 0
    while i < array.length do
      result = result.concat(writeField(array(i)))
      i = i + 1
    result

  private def writeNames(array: Array[String]): String =
    writeField(Integer.toString(array.length)).concat(writeFields(array))

  def write(value: TestClassRun): String = writeFields(arrayConcat(
    Array(
      value.framework.nameSbt,                             /* 0 */
      value.className,                                     /* 1 */
      writeBoolean(value.explicitlySpecified),             /* 2 */
      writeNames(value.testNames),                         /* 3 */
      writeNames(value.testWildcards)                      /* 4 */
    ),
    // array of length 4
    value.fingerprint match
      case annotated: AnnotatedFingerprint => Array(
        writeBoolean(true),                                /* 5 */
        annotated.annotationName,                          /* 6 */
        writeBoolean(annotated.isModule),                  /* 7 */
        "<dummy>"                                          /* 8 */
      )
      case subclass: SubclassFingerprint => Array(
        writeBoolean(false),                               /* 5 */
        subclass.superclassName,                           /* 6 */
        writeBoolean(subclass.isModule),                   /* 7 */
        writeBoolean(subclass.requireNoArgConstructor)     /* 8 */
      )
  ))

  final def read(string: String): TestClassRun =
    val strings: Array[String] = readFields(string, fieldCount)
    // Parse the names before loading the framework. The worker may be on Scala 2.12,
    // and a framework class built for Scala 3 is a separate load.
    val testNames: Array[String] = readNames(strings(3))
    val testWildcards: Array[String] = readNames(strings(4))
    TestClassRun(
      framework = TestFramework.forNameSbt(strings(0)).load,
      className = strings(1),
      explicitlySpecified = readBoolean(strings(2)),
      testNames = testNames,
      testWildcards = testWildcards,
      fingerprint =
        if readBoolean(strings(5))
        then Fingerprints.annotated(
          annotationName = strings(6),
          isModule = readBoolean(strings(7))
        )
        else Fingerprints.subclass(
          superclassName = strings(6),
          isModule = readBoolean(strings(7)),
          requireNoArgConstructor = readBoolean(strings(8))
        )
    )

  private def readNames(string: String): Array[String] =
    val counted: (String, String) = readField(string)
    val count: Int = Integer.parseInt(counted._1)
    val names: Array[String] = readFields(counted._2, count)
    names

  // Worker code runs on the project's Scala library, which may be 2.12.
  // Parse with java.lang.String methods. Scala 2.12 has no scala.collection.StringOps.
  private def readFields(string: String, count: Int): Array[String] =
    val result: Array[String] = new Array[String](count)
    var rest: String = string
    var i: Int = 0
    while i < count do
      val field: (String, String) = readField(rest)
      result(i) = field._1
      rest = field._2
      i = i + 1
    if !rest.isEmpty then
      throw IllegalArgumentException(s"Trailing TestClassRun data: $rest")
    result

  private def readField(string: String): (String, String) =
    val colon: Int = string.indexOf(':')
    if colon <= 0 then
      throw IllegalArgumentException(s"Invalid TestClassRun field: $string")
    val digits: String = string.substring(0, colon)
    if !allDigits(digits) then
      throw IllegalArgumentException(s"Invalid TestClassRun field: $string")
    val length: Int = Integer.parseInt(digits)
    val body: String = string.substring(colon + 1)
    if body.length < length then
      throw IllegalArgumentException(s"Truncated TestClassRun field: $string")
    (body.substring(0, length), body.substring(length))

  private def allDigits(digits: String): Boolean =
    var i: Int = 0
    var ok: Boolean = !digits.isEmpty
    while ok && i < digits.length do
      val ch: Char = digits.charAt(i)
      ok = ch >= '0' && ch <= '9'
      i = i + 1
    ok
