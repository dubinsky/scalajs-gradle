package org.podval.tools.scalanative

import org.podval.tools.nonjvm.{Named, TaskOption}

enum GC(name: String) extends Named(name) derives CanEqual:
  case None   extends GC("none")
  case Boehm  extends GC("boehm")
  case Immix  extends GC("immix")
  case Commix extends GC("commix")

object GC extends TaskOption.EnumOption[GC](
  "GC",
  ScalaNativeOptions.namespace,
  property = "gc",
  env = Some("GC")
):
  override def default: GC = Immix
  override def all: Seq[GC] = values.toSeq
