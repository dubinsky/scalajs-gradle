package org.podval.tools.backend

import org.gradle.api.provider.ProviderFactory

object IntelliJIdea:
  // ProviderFactory.systemProperty is a configuration-cache input. System.getProperty is not.
  def runningIn(providers: ProviderFactory): Boolean =
    Option(providers.systemProperty("idea.active").getOrNull).contains("true")
