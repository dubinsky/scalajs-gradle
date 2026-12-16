package org.podval.tools.scalajs

import org.podval.tools.nonjvm.Named

object UseJSPI extends Named.BooleanCompanion(
  "UseJSPI",
  key = Some("SCALAJS_USE_JSPI"),
  gradlePropertyName = Some("org.podval.tools.scalajs.useJSPI")
)
