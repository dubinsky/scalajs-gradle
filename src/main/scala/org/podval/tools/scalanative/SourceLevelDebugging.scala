package org.podval.tools.scalanative

import org.podval.tools.nonjvm.Named

object SourceLevelDebugging extends Named.BooleanCompanion(
  "SourceLevelDebugging",
  gradlePropertyName = Some("org.podval.tools.scalanative.sourceLevelDebugging")
)
