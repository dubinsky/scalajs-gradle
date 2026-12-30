package org.podval.tools.build

import org.scalatest.flatspec.AnyFlatSpec
import org.scalatest.matchers.should.Matchers
import java.nio.charset.StandardCharsets
import scala.collection.mutable.ListBuffer

class RunnerCallbackOutputStreamTest extends AnyFlatSpec, Matchers:
  "CallbackOutputStream" should "decode UTF-8 lines across chunk flushes, strip CRLF, and emit unterminated tails on close" in:
    val lines = ListBuffer.empty[String]
    val stream = new Runner.CallbackOutputStream(lines += _)

    // Split a 4-byte UTF-8 emoji across two chunks with a mid-character flush().
    val emojiBytes = "café 🚀\nsecond\r\n\n\r\ntail".getBytes(StandardCharsets.UTF_8)
    val splitAt = 7 // mid-emoji
    stream.write(emojiBytes, 0, splitAt)
    stream.flush()
    lines.toList shouldBe Nil
    stream.write(emojiBytes, splitAt, emojiBytes.length - splitAt)
    stream.flush()
    lines.toList shouldBe List("café 🚀", "second", "", "")
    stream.close()
    stream.close()

    lines.toList shouldBe List("café 🚀", "second", "", "", "tail")
