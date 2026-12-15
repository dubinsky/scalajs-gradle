package org.podval.tools.build

import org.podval.tools.jvm.JvmBackend
import org.podval.tools.scalajs.ScalaJSBackend
import org.podval.tools.scalanative.ScalaNativeBackend
import org.scalatest.flatspec.AnyFlatSpec
import org.scalatest.matchers.should.Matchers

class BackendParseTest extends AnyFlatSpec, Matchers:
  "Backend.parse" should "accept the source root and the backend name" in:
    Backend.parse("js") shouldBe Some(ScalaJSBackend)
    Backend.parse("Scala.js") shouldBe Some(ScalaJSBackend)
    Backend.parse("JVM") shouldBe Some(JvmBackend)
    Backend.parse("native") shouldBe Some(ScalaNativeBackend)
    Backend.parse("SCALA NATIVE") shouldBe Some(ScalaNativeBackend)

  it should "reject an unknown backend" in:
    Backend.parse("nope") shouldBe None
