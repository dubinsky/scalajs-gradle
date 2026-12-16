package org.podval.tools.scalajs

import org.podval.tools.nonjvm.Named

object SourceMap extends Named.BooleanCompanion(
  "SourceMap",
  key = Some("SCALAJS_SOURCE_MAP"),
  gradlePropertyName = Some("org.podval.tools.scalajs.sourceMap")
):
  override def default: Boolean = true
