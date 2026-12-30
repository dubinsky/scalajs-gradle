package org.podval.tools.scalajs

import org.podval.tools.nonjvm.{OptionNamespace, TaskOption}

object ScalaJSOptions:
  val namespace: OptionNamespace = OptionNamespace(
    gradlePrefix = "org.podval.tools.scalajs",
    envPrefix = "SCALAJS"
  )

  val checkIR        : TaskOption.BooleanOption = namespace.boolean("CheckIR"       , "checkIR"       , Some("CHECK_IR"))
  val minify         : TaskOption.BooleanOption = namespace.boolean("Minify"        , "minify"        , Some("MINIFY"))
  val productionMode : TaskOption.BooleanOption = namespace.boolean("ProductionMode", "productionMode", Some("PRODUCTION_MODE"))
  val prettyPrint    : TaskOption.BooleanOption = namespace.boolean("PrettyPrint"   , "prettyPrint"   , Some("PRETTY_PRINT"))
  val sourceMap      : TaskOption.BooleanOption = namespace.boolean("SourceMap"     , "sourceMap"     , Some("SOURCE_MAP"), default = true)
  val useJSPI        : TaskOption.BooleanOption = namespace.boolean("UseJSPI"       , "useJSPI"       , Some("USE_JSPI"))
  val useWebAssembly : TaskOption.BooleanOption = namespace.boolean("UseWebAssembly", "useWebAssembly", Some("USE_WEBASSEMBLY"))
  val jsHeader       : TaskOption.StringOption  = namespace.string ("JsHeader"      , "jsHeader"      , Some("JS_HEADER"))
  val smallModulesFor: TaskOption.ListOption    = namespace.list   ("SmallModulesFor", "smallModulesFor", Some("SMALL_MODULES_FOR"))

  val mainMethodHasArgs: TaskOption.BooleanOption = TaskOption.BooleanOption("MainMethodHasArgs")
