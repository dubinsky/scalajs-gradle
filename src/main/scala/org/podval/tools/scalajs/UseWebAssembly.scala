package org.podval.tools.scalajs

import org.podval.tools.nonjvm.Named

object UseWebAssembly extends Named.BooleanCompanion(
  "UseWebAssembly",
  key = Some("SCALAJS_USE_WEBASSEMBLY"),
  gradlePropertyName = Some("org.podval.tools.scalajs.useWebAssembly")
)
