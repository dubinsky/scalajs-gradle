package org.podval.tools.scalajs

import org.podval.tools.nonjvm.{Named, TaskOption}

enum ModuleSplitStyle(name: String) extends Named(name) derives CanEqual:
  case FewestModules   extends ModuleSplitStyle("FewestModules")
  case SmallestModules extends ModuleSplitStyle("SmallestModules")
  case SmallModulesFor extends ModuleSplitStyle("SmallModulesFor")

object ModuleSplitStyle extends TaskOption.EnumOption[ModuleSplitStyle](
  "ModuleSplitStyle",
  ScalaJSOptions.namespace,
  property = "moduleSplitStyle",
  env = Some("MODULE_SPLIT_STYLE")
):
  override def default: ModuleSplitStyle = FewestModules
  override def all: Seq[ModuleSplitStyle] = values.toSeq
