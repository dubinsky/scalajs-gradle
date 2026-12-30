package org.podval.tools.scalanative

import org.podval.tools.nonjvm.{Named, TaskOption}

enum Mode(name: String) extends Named(name) derives CanEqual:
  case Debug       extends Mode("debug")
  case ReleaseFast extends Mode("release-fast")
  case ReleaseSize extends Mode("release-size")
  case ReleaseFull extends Mode("release-full")

object Mode extends TaskOption.EnumOption[Mode](
  "Mode",
  ScalaNativeOptions.namespace,
  property = "mode",
  env = Some("MODE")
):
  override def default: Mode = Debug
  override def all: Seq[Mode] = values.toSeq
