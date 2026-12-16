package org.podval.tools.scalajs

import org.podval.tools.nonjvm.Named

object PrettyPrint extends Named.BooleanCompanion(
  "PrettyPrint",
  key = Some("SCALAJS_PRETTY_PRINT"),
  gradlePropertyName = Some("org.podval.tools.scalajs.prettyPrint")
)
