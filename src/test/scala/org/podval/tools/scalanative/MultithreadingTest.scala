package org.podval.tools.scalanative

import org.scalatest.flatspec.AnyFlatSpec
import org.scalatest.matchers.should.Matchers

class MultithreadingTest extends AnyFlatSpec, Matchers:
  "Multithreading" should "use the names detect, true, and false" in:
    Multithreading.Detect.name shouldBe "detect"
    Multithreading.True.name shouldBe "true"
    Multithreading.False.name shouldBe "false"

  it should "default to Detect" in:
    Multithreading.default shouldBe Multithreading.Detect

  it should "map detect to None and the booleans to Some" in:
    Multithreading.Detect.toOption shouldBe None
    Multithreading.True.toOption shouldBe Some(true)
    Multithreading.False.toOption shouldBe Some(false)
