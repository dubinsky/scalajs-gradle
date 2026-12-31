package org.podval.tools.backend

import org.gradle.api.{GradleException, Project}
import org.gradle.api.plugins.scala.ScalaPluginExtension
import org.podval.tools.build.{ScalaVersion, Version}
import org.podval.tools.util.{Extensions, Projects}
import java.io.File

abstract class WithProject(val project: Project):
  final def name: String = Projects.projectDirName(project)

  final def is(candidate: Project): Boolean = candidate eq project

  final def error(message: String): Nothing =
    throw GradleException(s"${pluginMessage(message)}")
  
  final def info(message: String): Unit =
    project.getLogger.info("{}", Array[AnyRef](pluginMessage(message))*)
  
  private def pluginMessage(message: String): String =
    s"Plugin 'org.podval.tools.scala' in $project: $message.\nDocumentation: https://github.com/dubinsky/scalajs-gradle"

  final def srcDirectory: File = File(Projects.projectDir(project), "src")

  final protected def getScalaVersionFromScalaExtension: ScalaVersion = findScalaVersion
    .getOrElse(error(
      s"""Scala version data is not supported when Scala version is inferred from the Scala library dependency;
         |set Scala version on the Scala plugin's extension instead: `scala.scalaVersion=...`""".stripMargin
    ))

  private def findScalaVersion: Option[ScalaVersion] = findScalaExtension
    .map(_.getScalaVersion)
    .flatMap(Version(_))
    .map(ScalaVersion(_))

  private def findScalaExtension: Option[ScalaPluginExtension] = Extensions
    .findByType(project, classOf[ScalaPluginExtension])

