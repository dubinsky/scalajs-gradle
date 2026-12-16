package org.podval.tools.scalajs

import org.podval.tools.nonjvm.Named

object Minify extends Named.BooleanCompanion(
  "Minify",
  key = Some("SCALAJS_MINIFY"),
  gradlePropertyName = Some("org.podval.tools.scalajs.minify")
)
