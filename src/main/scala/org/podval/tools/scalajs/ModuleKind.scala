package org.podval.tools.scalajs

import org.podval.tools.nonjvm.{Named, TaskOption}

enum ModuleKind(name: String) extends Named(name) derives CanEqual:
  case NoModule       extends ModuleKind("NoModule")
  case ESModule       extends ModuleKind("ESModule")
  case CommonJSModule extends ModuleKind("CommonJSModule")

object ModuleKind extends TaskOption.EnumOption[ModuleKind](
  "ModuleKind",
  ScalaJSOptions.namespace,
  property = "moduleKind",
  env = Some("MODULE_KIND")
):
  override def default: ModuleKind = NoModule
  override def all: Seq[ModuleKind] = values.toSeq
