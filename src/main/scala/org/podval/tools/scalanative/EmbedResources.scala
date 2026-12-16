package org.podval.tools.scalanative

import org.podval.tools.nonjvm.Named

object EmbedResources extends Named.BooleanCompanion(
  "EmbedResources",
  gradlePropertyName = Some("org.podval.tools.scalanative.embedResources")
)
