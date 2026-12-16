package org.podval.tools.scalajs

import org.podval.tools.nonjvm.Named

object CheckIR extends Named.BooleanCompanion(
  "CheckIR",
  key = Some("SCALAJS_CHECK_IR"),
  gradlePropertyName = Some("org.podval.tools.scalajs.checkIR")
)
