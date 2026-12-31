package org.podval.tools.build

import org.gradle.api.tasks.testing.TestFailure
import org.scalatest.flatspec.AnyFlatSpec
import org.scalatest.matchers.should.Matchers
import java.io.File

class SourceMapperTest extends AnyFlatSpec, Matchers:
  "sourceMap" should "return the original failure when the raw failure is null" in:
    val failure = new TestFailure:
      override def getRawFailure: Throwable = null
      override def getDetails = null
      override def getCauses: java.util.List[TestFailure] = java.util.List.of()
    mapper.sourceMap(failure) should be theSameInstanceAs failure

  it should "map a cause and show a file URI as a filesystem path" in:
    val source = File("src/main/scala/example/Boom.scala").getAbsoluteFile
    val cause = new RuntimeException("cause")
    cause.setStackTrace(Array(frame(source, 4)))
    val failure = new RuntimeException("boom", cause)
    failure.setStackTrace(Array(frame(source, 8)))
    val mapped = mapper.sourceMap(TestFailure.fromTestFrameworkFailure(failure))
    mapped.getRawFailure.getMessage should include(source.getPath)
    mapped.getRawFailure.getMessage should not include "file:"
    mapped.getCauses shouldBe empty
    mapped.getRawFailure.getCause.getStackTrace.head.getFileName shouldBe source.getPath

  private def mapper: SourceMapper = new SourceMapper:
    override protected def getMapping(line: Int, column: Int): Option[SourceMapper.SourceLocation] =
      Some(SourceMapper.SourceLocation(File("src/main/scala/example/Boom.scala").getAbsoluteFile.toURI.toString, line, 1))

  private def frame(source: File, line: Int): StackTraceElement =
    StackTraceElement("example.Boom", "run", source.getName, line)
