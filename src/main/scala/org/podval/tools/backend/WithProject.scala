package org.podval.tools.backend

import org.gradle.api.{GradleException, Project}
import org.gradle.api.plugins.scala.ScalaPluginExtension
import org.podval.tools.build.{ScalaVersion, Version}
import org.podval.tools.util.{Extensions, Projects}
import java.io.File

abstract class WithProject(val project: Project):
  final def name: String = Projects.projectDirName(project)

  final def is(candidate: Project): Boolean = Projects.projectDirName(candidate) == name

  final def error(message: String): Nothing =
    throw GradleException(s"${pluginMessage(message)}")
  
  final def info(message: String): Unit =
    project.getLogger.info(pluginMessage(message), null, null, null)
  
  private def pluginMessage(message: String): String =
    s"Plugin 'org.podval.tools.scala' in $project: $message.\nDocumentation: https://github.com/dubinsky/scalajs-gradle"

  final def srcDirectory: File = File(Projects.projectDir(project), "src")

  final protected def getScalaVersionFromScalaExtension: ScalaVersion = findScalaVersion
    .getOrElse(error(
      s"""Scala version data is not supported when Scala version is inferred from the Scala library dependency;
         |set Scala version on the Scala plugin's extension instead: `scala.scalaVersion=...`""".stripMargin
    ))

  final def setScalaVersion(version: ScalaVersion): Unit = findScalaExtension
    .getOrElse(error("Scala plugin extension is missing"))
    .getScalaVersion
    .set(version.toString)

  // A child build script that already assigned scala.scalaVersion keeps that value.
  final def setScalaVersionIfAbsent(version: ScalaVersion): Unit =
    val property = findScalaExtension
      .getOrElse(error("Scala plugin extension is missing"))
      .getScalaVersion
    if !property.isPresent then property.set(version.toString)

  private def findScalaVersion: Option[ScalaVersion] = findScalaExtension
    .map(_.getScalaVersion)
    .flatMap(Version(_))
    .map(ScalaVersion(_))

  private def findScalaExtension: Option[ScalaPluginExtension] = Extensions
    .findByType(project, classOf[ScalaPluginExtension])

