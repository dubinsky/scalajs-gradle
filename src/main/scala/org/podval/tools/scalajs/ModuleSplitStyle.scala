package org.podval.tools.scalajs

import org.podval.tools.nonjvm.Named

enum ModuleSplitStyle(name: String) extends Named(name) derives CanEqual:
  case FewestModules   extends ModuleSplitStyle("FewestModules")
  case SmallestModules extends ModuleSplitStyle("SmallestModules")
  case SmallModulesFor extends ModuleSplitStyle("SmallModulesFor")

object ModuleSplitStyle extends Named.Companion[ModuleSplitStyle](
  "ModuleSplitStyle",
  key = Some("SCALAJS_MODULE_SPLIT_STYLE"),
  gradlePropertyName = Some("org.podval.tools.scalajs.moduleSplitStyle")
):
  override def default: ModuleSplitStyle = FewestModules
  override def all: Seq[ModuleSplitStyle] = values.toSeq
  