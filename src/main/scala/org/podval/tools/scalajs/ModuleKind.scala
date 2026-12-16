package org.podval.tools.scalajs

import org.podval.tools.nonjvm.Named

enum ModuleKind(name: String) extends Named(name) derives CanEqual:
  case NoModule       extends ModuleKind("NoModule")
  case ESModule       extends ModuleKind("ESModule")
  case CommonJSModule extends ModuleKind("CommonJSModule")
  
object ModuleKind extends Named.Companion[ModuleKind](
  "ModuleKind",
  key = Some("SCALAJS_MODULE_KIND"),
  gradlePropertyName = Some("org.podval.tools.scalajs.moduleKind")
):
  override def default: ModuleKind = NoModule
  override def all: Seq[ModuleKind] = values.toSeq
