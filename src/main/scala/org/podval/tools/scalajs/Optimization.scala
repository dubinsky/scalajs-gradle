package org.podval.tools.scalajs

import org.podval.tools.nonjvm.{Named, TaskOption}

enum Optimization(name: String) extends Named(name) derives CanEqual:
  case Fast extends Optimization("Fast")
  case Full extends Optimization("Full")

object Optimization extends TaskOption.EnumOption[Optimization](
  "Optimization",
  ScalaJSOptions.namespace,
  property = "optimization",
  env = Some("OPTIMIZATION")
):
  override def default: Optimization = Fast
  override def all: Seq[Optimization] = values.toSeq
