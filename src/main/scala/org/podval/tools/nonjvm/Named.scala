package org.podval.tools.nonjvm

import org.gradle.api.GradleException
import org.gradle.api.provider.{Property, ProviderFactory}

open class Named(val name: String)

object Named:
  abstract class Companion[N <: Named](what: String, key: Option[String] = None):
    def default: N

    def all: Seq[N]

    final def apply(property: Property[String]): N = forName(property.get)

    // No environment variable. Callers that have a key use the ProviderFactory overload.
    final def convention(property: Property[String]): Property[String] =
      require(key.isEmpty, s"$what is read from the environment; pass a ProviderFactory")
      property.convention(default.name)

    final def convention(property: Property[String], providers: ProviderFactory): Property[String] =
      property.convention(discoveredName(providers))

    private def forName(name: String): N = all
      .find(_.name == name)
      .getOrElse(throw GradleException(s"Invalid $what '$name'."))

    // Read during task realization. environmentVariable is tracked for the configuration cache.
    // forName runs here so an illegal value still fails when the task is realized.
    private def discoveredName(providers: ProviderFactory): String = key
      .flatMap(envKey => Option(providers.environmentVariable(envKey).getOrNull))
      .filterNot(_.isEmpty)
      .map(forName(_).name)
      .getOrElse(default.name)

  abstract class BooleanCompanion(what: String, key: Option[String] = None):
    def default: Boolean = false

    final def apply(property: Property[Boolean]): Boolean = property.get

    final def convention(property: Property[Boolean]): Property[Boolean] =
      require(key.isEmpty, s"$what is read from the environment; pass a ProviderFactory")
      property.convention(default)

    final def convention(property: Property[Boolean], providers: ProviderFactory): Property[Boolean] =
      property.convention(discovered(providers))

    private def discovered(providers: ProviderFactory): Boolean = key
      .flatMap(envKey => Option(providers.environmentVariable(envKey).getOrNull))
      .filterNot(_.isEmpty)
      .map(_.toBoolean)
      .getOrElse(default)
