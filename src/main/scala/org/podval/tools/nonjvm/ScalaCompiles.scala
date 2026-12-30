package org.podval.tools.nonjvm

import org.gradle.api.Project
import org.gradle.api.artifacts.Configuration
import org.gradle.api.tasks.scala.ScalaCompile
import org.podval.tools.util.{Configurations, Tasks}
import org.slf4j.{Logger, LoggerFactory}
import scala.jdk.CollectionConverters.{ListHasAsScala, SeqHasAsJava}

object ScalaCompiles:
  private val logger: Logger = LoggerFactory.getLogger(getClass)

  // Scala 3.8+ publishes a standard library built with JDK 17.
  // The compiler requires an explicit Java platform version when the running JDK is newer.
  val javaOutputVersionParameter: String = "-java-output-version:17"

  def javaOutputVersionToAdd(parameters: Seq[String], scala3LibraryCompiledByScala3: Boolean): Option[String] =
    if !scala3LibraryCompiledByScala3 then None
    else if parameters.exists(isJavaOutputVersion) then None
    else Some(javaOutputVersionParameter)

  private def isJavaOutputVersion(parameter: String): Boolean =
    parameter.startsWith("-release") || parameter.startsWith("-java-output-version")

  def configureJavaOutputVersion(project: Project, scala3LibraryCompiledByScala3: Boolean): Unit =
    Tasks.configureEach(
      project,
      classOf[ScalaCompile],
      (scalaCompile: ScalaCompile) =>
        javaOutputVersionToAdd(parametersOf(scalaCompile), scala3LibraryCompiledByScala3)
          .foreach(parameter => ensureParameters(scalaCompile, Seq(parameter)))
    )

  def configure(project: Project, scalaCompileParameters: Seq[String]): Unit =
    val mainCompileTaskName: String = Configurations.sourceSet(project, isTest = false).getCompileTaskName("scala")
    val testPlugins: Configuration = Configurations.configuration(project, Configurations.testScalaCompilerPluginsName)
    Tasks.configureEach(
      project,
      classOf[ScalaCompile],
      (scalaCompile: ScalaCompile) =>
        ensureParameters(scalaCompile, scalaCompileParameters)
        if scalaCompile.getName != mainCompileTaskName then
          addScalaCompilerPlugins(scalaCompile, testPlugins)
    )

  private def parametersOf(scalaCompile: ScalaCompile): List[String] =
    Option(scalaCompile.getScalaCompileOptions.getAdditionalParameters) // nullable
      .map(_.asScala.toList)
      .getOrElse(List.empty)

  private def ensureParameters(scalaCompile: ScalaCompile, toAdd: Seq[String]): Unit =
    val parameters: List[String] = parametersOf(scalaCompile)

    val parametersNew: List[String] = toAdd.foldLeft(parameters) {
      case (parameters, parameter) =>
        if parameters.contains(parameter) then parameters else
          logger.info(s"scalaCompileOptions.additionalParameters of the ${scalaCompile.getName} task: adding '$parameter'.")
          parameters :+ parameter
    }

    if parametersNew.length != parameters.length then
      // Keep a mutable ArrayList so downstream build scripts can still call additionalParameters.add(...) / <<.
      scalaCompile
        .getScalaCompileOptions
        .setAdditionalParameters(new java.util.ArrayList[String](parametersNew.asJava))

  private def addScalaCompilerPlugins(scalaCompile: ScalaCompile, configuration: Configuration): Unit =
    // Gradle's ScalaBasePlugin already wires `scalaCompilerPlugins` onto ScalaCompile tasks.
    // Compose extra compiler plugins lazily without resolving the configuration during evaluation.
    scalaCompile.setScalaCompilerPlugins(Option(scalaCompile.getScalaCompilerPlugins)
      .map(_.plus(configuration))
      .getOrElse(configuration)
    )
