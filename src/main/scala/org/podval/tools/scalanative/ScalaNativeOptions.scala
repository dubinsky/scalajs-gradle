package org.podval.tools.scalanative

import org.podval.tools.nonjvm.{OptionNamespace, TaskOption}

object ScalaNativeOptions:
  val namespace: OptionNamespace = OptionNamespace(
    gradlePrefix = "org.podval.tools.scalanative",
    envPrefix = "SCALANATIVE"
  )

  val embedResources      : TaskOption.BooleanOption = namespace.boolean("EmbedResources"      , "embedResources")
  val optimize            : TaskOption.BooleanOption = namespace.boolean("Optimize"            , "optimize", Some("OPTIMIZE"), default = true)
  val sourceLevelDebugging: TaskOption.BooleanOption = namespace.boolean("SourceLevelDebugging", "sourceLevelDebugging")
  val compileOptions      : TaskOption.ListOption    = namespace.list   ("CompileOptions"      , "compileOptions")
  val linkingOptions      : TaskOption.ListOption    = namespace.list   ("LinkingOptions"      , "linkingOptions")
