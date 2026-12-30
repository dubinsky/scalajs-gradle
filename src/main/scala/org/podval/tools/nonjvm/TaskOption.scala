package org.podval.tools.nonjvm

import org.gradle.api.{GradleException, Transformer}
import org.gradle.api.provider.{ListProperty, Property, Provider, ProviderFactory}
import scala.jdk.CollectionConverters.{ListHasAsScala, SeqHasAsJava}

final class OptionNamespace(
  val gradlePrefix: String,
  val envPrefix: String
):
  def gradleProperty(name: String): String = s"$gradlePrefix.$name"
  def envVar(name: String): String = s"${envPrefix}_$name"

  def boolean(
    what: String,
    property: String,
    env: Option[String] = None,
    default: Boolean = false
  ): TaskOption.BooleanOption = TaskOption.BooleanOption(
    what = what,
    gradlePropertyName = Some(gradleProperty(property)),
    envKey = env.map(envVar),
    default = default
  )

  def string(
    what: String,
    property: String,
    env: Option[String] = None,
    default: String = ""
  ): TaskOption.StringOption = TaskOption.StringOption(
    what = what,
    gradlePropertyName = Some(gradleProperty(property)),
    envKey = env.map(envVar),
    default = default
  )

  def list(
    what: String,
    property: String,
    env: Option[String] = None
  ): TaskOption.ListOption = TaskOption.ListOption(
    what = what,
    gradlePropertyName = Some(gradleProperty(property)),
    envKey = env.map(envVar)
  )

object TaskOption:
  // Gradle property, then environment variable, then the fallback.
  // An empty string is absent, so it falls through.
  // The override is read here, while the task is realized. ProviderFactory.gradleProperty and
  // environmentVariable are the configuration-cache inputs; reading them eagerly avoids leaving
  // a Scala function inside build-configuration providers that run before the plugin class loader
  // loads on configuration-cache reuse. Parsing runs here too, so an illegal override fails when
  // the task is realized. When no override is present, a lazy fallback Provider is wired directly
  // into Property.convention without evaluating it early.
  private def overrideValue(
    providers: ProviderFactory,
    gradlePropertyName: Option[String],
    envKey: Option[String]
  ): Option[String] =
    def present(key: Option[String], read: String => Provider[String]): Option[String] =
      key.flatMap(name => Option(read(name).getOrNull).filter(_.nonEmpty))
    present(gradlePropertyName, providers.gradleProperty)
      .orElse(present(envKey, providers.environmentVariable))

  // Named Transformers for lazy task-property conventions: Gradle's configuration cache serializes
  // lazy Provider chains by class name and cannot reload JDK hidden lambda classes (`$$Lambda`).
  final class EqualsTransformer(expected: String) extends Transformer[Boolean, String]:
    override def transform(value: String): Boolean = value == expected

  final class NonEmptyChoiceTransformer(
    whenNonEmpty: String,
    whenEmpty: String
  ) extends Transformer[String, String]:
    override def transform(value: String): String =
      if value.nonEmpty then whenNonEmpty else whenEmpty

  private def splitComma(value: String): java.util.List[String] =
    value.split(',').toSeq.map(_.trim).filter(_.nonEmpty).asJava

  abstract class EnumOption[N <: Named](
    val what: String,
    gradlePropertyName: Option[String] = None,
    envKey: Option[String] = None
  ):
    def this(
      what: String,
      namespace: OptionNamespace,
      property: String
    ) = this(
      what = what,
      gradlePropertyName = Some(namespace.gradleProperty(property)),
      envKey = None
    )

    def this(
      what: String,
      namespace: OptionNamespace,
      property: String,
      env: Option[String]
    ) = this(
      what = what,
      gradlePropertyName = Some(namespace.gradleProperty(property)),
      envKey = env.map(namespace.envVar)
    )

    def default: N
    def all: Seq[N]

    final def parse(name: String): N = all
      .find(_.name == name)
      .getOrElse(throw GradleException(s"Invalid $what '$name'. Allowed values: ${all.map(_.name).mkString(", ")}."))

    final def apply(property: Property[String]): N = parse(property.get)

    final def convention(property: Property[String]): Property[String] =
      require(
        envKey.isEmpty && gradlePropertyName.isEmpty,
        s"$what is read from a Gradle property or the environment; pass a ProviderFactory"
      )
      property.convention(default.name)

    final def convention(property: Property[String], providers: ProviderFactory): Property[String] =
      val resolved: String = overrideValue(providers, gradlePropertyName, envKey)
        .map(parse(_).name)
        .getOrElse(default.name)
      property.convention(resolved)

    final def convention(
      property: Property[String],
      providers: ProviderFactory,
      fallback: Provider[String]
    ): Property[String] =
      overrideValue(providers, gradlePropertyName, envKey) match
        case Some(raw) => property.convention(parse(raw).name)
        case None      => property.convention(fallback)

  final class BooleanOption(
    val what: String,
    gradlePropertyName: Option[String] = None,
    envKey: Option[String] = None,
    val default: Boolean = false
  ):
    def apply(property: Property[Boolean]): Boolean = property.get

    def convention(property: Property[Boolean]): Property[Boolean] =
      require(
        envKey.isEmpty && gradlePropertyName.isEmpty,
        s"$what is read from a Gradle property or the environment; pass a ProviderFactory"
      )
      property.convention(default)

    def convention(property: Property[Boolean], providers: ProviderFactory): Property[Boolean] =
      val resolved: Boolean = overrideValue(providers, gradlePropertyName, envKey)
        .map(parse)
        .getOrElse(default)
      property.convention(resolved)

    def convention(
      property: Property[Boolean],
      providers: ProviderFactory,
      fallback: Provider[Boolean]
    ): Property[Boolean] =
      overrideValue(providers, gradlePropertyName, envKey) match
        case Some(raw) => property.convention(parse(raw))
        case None      => property.convention(fallback)

    private def parse(value: String): Boolean =
      if value.equalsIgnoreCase("true") then true
      else if value.equalsIgnoreCase("false") then false
      else throw GradleException(s"Invalid $what '$value'. Allowed values: true, false.")

  final class StringOption(
    val what: String,
    gradlePropertyName: Option[String] = None,
    envKey: Option[String] = None,
    val default: String = ""
  ):
    def apply(property: Property[String]): String = property.get

    def convention(property: Property[String], providers: ProviderFactory): Property[String] =
      property.convention(overrideValue(providers, gradlePropertyName, envKey).getOrElse(default))

  // A Gradle property or environment variable is split on commas.
  // An argument that itself contains a comma is set on the task.
  final class ListOption(
    val what: String,
    gradlePropertyName: Option[String] = None,
    envKey: Option[String] = None
  ):
    def apply(property: ListProperty[String]): List[String] = property.get.asScala.toList

    def convention(property: ListProperty[String], providers: ProviderFactory): ListProperty[String] =
      property.convention(
        overrideValue(providers, gradlePropertyName, envKey)
          .map(splitComma)
          .getOrElse(java.util.List.of())
      )
