package org.podval.tools.scalanative

import org.podval.tools.nonjvm.Named

enum Sanitizer(name: String) extends Named(name) derives CanEqual:
  case None extends Sanitizer("none")
  case Address extends Sanitizer("address")
  case Thread extends Sanitizer("thread")
  case Undefined extends Sanitizer("undefined")

object Sanitizer extends Named.Companion[Sanitizer](
  "Sanitizer",
  gradlePropertyName = Some("org.podval.tools.scalanative.sanitizer")
):
  override def default: Sanitizer = None
  override def all: Seq[Sanitizer] = values.toSeq
