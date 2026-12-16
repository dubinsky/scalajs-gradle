package org.podval.tools.scalanative

import org.podval.tools.nonjvm.Named

object Optimize extends Named.BooleanCompanion(
  "Optimize",
  key = Some("SCALANATIVE_OPTIMIZE"),
  gradlePropertyName = Some("org.podval.tools.scalanative.optimize")
):
  override def default: Boolean = true
