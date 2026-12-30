package org.podval.tools.scalanative

import org.podval.tools.nonjvm.{Named, TaskOption}

enum LTO(name: String) extends Named(name) derives CanEqual:
  case None extends LTO("none")
  case Thin extends LTO("thin")
  case Full extends LTO("full")

object LTO extends TaskOption.EnumOption[LTO](
  "LTO",
  ScalaNativeOptions.namespace,
  property = "lto",
  env = Some("LTO")
):
  override def default: LTO = None
  override def all: Seq[LTO] = values.toSeq
