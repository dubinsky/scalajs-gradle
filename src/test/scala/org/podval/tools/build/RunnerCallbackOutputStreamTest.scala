package org.podval.tools.build

import org.scalatest.flatspec.AnyFlatSpec
import org.scalatest.matchers.should.Matchers
import java.nio.charset.StandardCharsets
import scala.collection.mutable.ListBuffer

class RunnerCallbackOutputStreamTest extends AnyFlatSpec, Matchers:
  "CallbackOutputStream" should "decode UTF-8 lines, strip CRLF, and flush unterminated tails" in:
    val lines = ListBuffer.empty[String]
    val stream = new Runner.CallbackOutputStream(lines += _)

    stream.write("café 🚀\nsecond\r\n\n\r\ntail".getBytes(StandardCharsets.UTF_8))
    stream.flush()
    stream.flush()

    lines.toList shouldBe List("café 🚀", "second", "", "", "tail")
