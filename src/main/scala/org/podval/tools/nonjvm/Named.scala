package org.podval.tools.nonjvm

import org.gradle.api.GradleException
import org.gradle.api.provider.{ListProperty, Property, Provider, ProviderFactory}
import scala.jdk.CollectionConverters.SeqHasAsJava

open class Named(val name: String)

object Named:
  // Gradle property, then environment variable, then the fallback.
  // An empty string is absent, so it falls through.
  // The value is read here, while the task is realized. ProviderFactory.gradleProperty and
  // environmentVariable are the configuration-cache inputs. The convention stored on the task is
  // the plain value: a Scala function left inside the provider chain is not visible to the
  // configuration-cache class loader.
  // forName runs here, so an illegal value still fails when the task is realized.
  private def overrideValue(
    providers: ProviderFactory,
    gradlePropertyName: Option[String],
    envKey: Option[String]
  ): Option[String] =
    def present(key: Option[String], read: String => Provider[String]): Option[String] =
      key.flatMap(name => Option(read(name).getOrNull).filter(_.nonEmpty))
    present(gradlePropertyName, providers.gradleProperty)
      .orElse(present(envKey, providers.environmentVariable))

  def stringConvention(
    property: Property[String],
    providers: ProviderFactory,
    gradlePropertyName: String,
    envKey: String,
    default: String
  ): Property[String] =
    property.convention(overrideValue(providers, Some(gradlePropertyName), Some(envKey)).getOrElse(default))

  // A Gradle property or environment variable is split on commas.
  // An argument that itself contains a comma is set on the task.
  def listConvention(
    property: ListProperty[String],
    providers: ProviderFactory,
    gradlePropertyName: String,
    envKey: Option[String]
  ): ListProperty[String] =
    property.convention(
      overrideValue(providers, Some(gradlePropertyName), envKey)
        .map(splitComma)
        .getOrElse(java.util.List.of())
    )

  private def splitComma(value: String): java.util.List[String] =
    value.split(',').toSeq.map(_.trim).filter(_.nonEmpty).asJava

  abstract class Companion[N <: Named](
    what: String,
    key: Option[String] = None,
    gradlePropertyName: Option[String] = None
  ):
    def default: N

    def all: Seq[N]

    final def apply(property: Property[String]): N = forName(property.get)

    final def convention(property: Property[String]): Property[String] =
      require(
        key.isEmpty && gradlePropertyName.isEmpty,
        s"$what is read from a Gradle property or the environment; pass a ProviderFactory"
      )
      property.convention(default.name)

    final def convention(property: Property[String], providers: ProviderFactory): Property[String] =
      convention(property, providers, providers.provider(() => default.name))

    final def convention(
      property: Property[String],
      providers: ProviderFactory,
      fallback: Provider[String]
    ): Property[String] =
      property.convention(
        overrideValue(providers, gradlePropertyName, key).map(value => forName(value).name).getOrElse(fallback.get())
      )

    private def forName(name: String): N = all
      .find(_.name == name)
      .getOrElse(throw GradleException(s"Invalid $what '$name'. Allowed values: ${all.map(_.name).mkString(", ")}."))

  abstract class BooleanCompanion(
    what: String,
    key: Option[String] = None,
    gradlePropertyName: Option[String] = None
  ):
    def default: Boolean = false

    final def apply(property: Property[Boolean]): Boolean = property.get

    final def convention(property: Property[Boolean]): Property[Boolean] =
      require(
        key.isEmpty && gradlePropertyName.isEmpty,
        s"$what is read from a Gradle property or the environment; pass a ProviderFactory"
      )
      property.convention(default)

    final def convention(property: Property[Boolean], providers: ProviderFactory): Property[Boolean] =
      convention(property, providers, providers.provider(() => java.lang.Boolean.valueOf(default)))

    final def convention(
      property: Property[Boolean],
      providers: ProviderFactory,
      fallback: Provider[java.lang.Boolean]
    ): Property[Boolean] =
      def parse(value: String): Boolean =
        if value.equalsIgnoreCase("true") then true
        else if value.equalsIgnoreCase("false") then false
        else throw GradleException(s"Invalid $what '$value'. Allowed values: true, false.")

      val resolved: Boolean = overrideValue(providers, gradlePropertyName, key)
        .map(parse)
        .getOrElse(fallback.get().booleanValue)
      property.convention(resolved)
