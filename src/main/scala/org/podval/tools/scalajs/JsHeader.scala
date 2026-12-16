package org.podval.tools.scalajs

import org.gradle.api.provider.{Property, ProviderFactory}
import org.podval.tools.nonjvm.Named

object JsHeader:
  def convention(property: Property[String], providers: ProviderFactory): Property[String] =
    Named.stringConvention(
      property,
      providers,
      gradlePropertyName = "org.podval.tools.scalajs.jsHeader",
      envKey = "SCALAJS_JS_HEADER",
      default = ""
    )
