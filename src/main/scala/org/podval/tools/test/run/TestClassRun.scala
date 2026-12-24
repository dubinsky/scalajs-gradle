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
    array.foldLeft("")((result, value) => result.concat(writeField(value)))

  private def writeNames(array: Array[String]): String =
    writeField(array.length.toString).concat(writeFields(array))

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
    TestClassRun(
      framework = TestFramework.forNameSbt(strings(0)).load,
      className = strings(1),
      explicitlySpecified = readBoolean(strings(2)),
      testNames = readNames(strings(3)),
      testWildcards = readNames(strings(4)),
      fingerprint =
        if readBoolean(strings(5))
        then new AnnotatedFingerprint:
          override val annotationName: String = strings(6)
          override val isModule: Boolean = readBoolean(strings(7))
          override def toString: String = s"AnnotatedFingerprint($annotationName, isModule=$isModule)"
        else new SubclassFingerprint:
          override val superclassName: String = strings(6)
          override val isModule: Boolean = readBoolean(strings(7))
          override val requireNoArgConstructor: Boolean = readBoolean(strings(8))
          override def toString: String = s"SubclassFingerprint($superclassName, isModule=$isModule, requireNoArgConstructor=$requireNoArgConstructor)"
    )

  private def readNames(string: String): Array[String] =
    val counted: (String, String) = readField(string)
    val count: Int = counted._1.toInt
    val names: Array[String] = readFields(counted._2, count)
    names

  private def readFields(string: String, count: Int): Array[String] =
    val (fields, rest) = (0 until count).foldLeft((List.empty[String], string)):
      case ((fields, rest), _) =>
        val (field, next) = readField(rest)
        (field :: fields, next)
    if rest.nonEmpty then
      throw IllegalArgumentException(s"Trailing TestClassRun data: $rest")
    fields.reverse.toArray

  private def readField(string: String): (String, String) =
    val (digits, afterDigits) = string.span(ch => ch >= '0' && ch <= '9')
    if digits.isEmpty || !afterDigits.startsWith(":") then
      throw IllegalArgumentException(s"Invalid TestClassRun field: $string")
    val length: Int = digits.toInt
    val body: String = afterDigits.drop(1)
    if body.length < length then
      throw IllegalArgumentException(s"Truncated TestClassRun field: $string")
    (body.take(length), body.drop(length))
