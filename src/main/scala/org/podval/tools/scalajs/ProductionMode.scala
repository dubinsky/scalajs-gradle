package org.podval.tools.scalajs

import org.podval.tools.nonjvm.Named

object ProductionMode extends Named.BooleanCompanion(
  "ProductionMode",
  key = Some("SCALAJS_PRODUCTION_MODE"),
  gradlePropertyName = Some("org.podval.tools.scalajs.productionMode")
)
