package org.podval.tools.build

import org.gradle.api.internal.tasks.testing.{AssertionFailureDetails, DefaultTestFailure, DefaultTestFailureDetails}
import org.gradle.api.tasks.testing.{TestExecutionException, TestFailure, TestFailureDetails}
import org.gradle.internal.serialize.PlaceholderExceptionSupport
import scala.annotation.tailrec
import scala.jdk.CollectionConverters.{ListHasAsScala, SeqHasAsJava}
import java.net.URI
import java.nio.file.Paths

abstract class SourceMapper:
  protected def getMapping(line: Int, column: Int): Option[SourceMapper.SourceLocation]

  final def sourceMap(testFailure: TestFailure): TestFailure =
    Option(testFailure.getRawFailure).fold(testFailure): throwable =>
      val mappings: Array[(Option[SourceMapper.SourceLocation], StackTraceElement)] =
        for stackTraceElement: StackTraceElement <- throwable.getStackTrace yield
          val mapping: Option[SourceMapper.SourceLocation] = getMapping(stackTraceElement.getLineNumber, 1)

          val newStackTraceElement: StackTraceElement = mapping.fold(stackTraceElement): (sourceLocation: SourceMapper.SourceLocation) =>
            StackTraceElement(
              stackTraceElement.getClassLoaderName,
              stackTraceElement.getModuleName,
              stackTraceElement.getModuleVersion,
              stackTraceElement.getClassName,
              stackTraceElement.getMethodName,
              SourceMapper.filePath(sourceLocation.file),
              sourceLocation.line
          )

          mapping -> newStackTraceElement

      val location: String = mappings
        .flatMap(_._1)
        .find(_.file.startsWith("file:"))
        .fold(""): (sourceLocation: SourceMapper.SourceLocation) =>
          val filePath: String = SourceMapper.filePath(sourceLocation.file)
          s" ($filePath:${sourceLocation.line}:${sourceLocation.column})"

      val details: TestFailureDetails = testFailure.getDetails
      val message: String = Option(details.getMessage).getOrElse(s"$throwable was thrown")
      val mappedCause: Throwable = Option(throwable.getCause).map(SourceMapper.mapThrowable(this, _)).orNull
      val throwableMapped: Throwable = TestExecutionException(s"$message$location", mappedCause)
      throwableMapped.setStackTrace(mappings.map(_._2))

      val className: String = throwable match
        case e: PlaceholderExceptionSupport => e.getExceptionClassName
        case _ => throwable.getClass.getName
      val stacktrace: String = SourceMapper.stacktraceOf(throwableMapped)
      val mappedDetails: TestFailureDetails =
        if details.isAssertionFailure then
          AssertionFailureDetails(
            message,
            className,
            stacktrace,
            details.getExpected,
            details.getActual
          )
        else
          DefaultTestFailureDetails(
            message,
            className,
            stacktrace
          )

      // Based on `DefaultTestFailure`.
      DefaultTestFailure(
        throwableMapped,
        mappedDetails,
        testFailure.getCauses.asScala.map(sourceMap).asJava
      )

object SourceMapper:
  final class SourceLocation(
    val file: String,
    val line: Int,
    val column: Int
  )

  private def mapThrowable(mapper: SourceMapper, throwable: Throwable): Throwable =
    val mapped = mapper.sourceMap(TestFailure.fromTestFrameworkFailure(throwable))
    mapped.getRawFailure

  private def filePath(file: String): String =
    try Paths.get(URI.create(file)).toString
    catch case _: Exception => file

  @tailrec
  private def stacktraceOf(throwable: Throwable): String =
    try
      val out = java.io.StringWriter()
      throwable.printStackTrace(java.io.PrintWriter(out))
      out.toString
    catch
      case t: Exception => stacktraceOf(t)
