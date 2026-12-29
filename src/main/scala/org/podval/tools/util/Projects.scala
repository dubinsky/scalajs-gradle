package org.podval.tools.util

import org.gradle.api.file.DirectoryProperty
import org.gradle.api.{Plugin, Project}
import scala.jdk.CollectionConverters.MapHasAsScala
import java.io.File

object Projects:
  def gradleUserHomeDir(project: Project): File = project.getGradle.getGradleUserHomeDir

  def applyPlugin[P <: Plugin[Project]](project: Project, pluginClass: Class[P]): Unit = project
    .getPluginManager
    .apply(pluginClass)

  def parent(project: Project): Option[Project] = Option(project.getParent)

  def projectDir(project: Project): File = project.getProjectDir
  
  def projectDirName(project: Project): String = projectDir(project).getName

  // We look up direct child projects by their *directory* names, not by their *project* names,
  // so `Option(project.findProject(name))` does not do it for projects renamed in `settings.gradle` ;)
  def findSubProject(project: Project, name: String): Option[Project] = project
    .getChildProjects
    .asScala
    .values
    .find(projectDirName(_) == name)

  def findProperty(project: Project, propertyName: String): Option[String] =
    Option(project.findProperty(propertyName)).map(_.toString)

  private def buildDirectoryProperty(project: Project): DirectoryProperty = project
    .getLayout
    .getBuildDirectory

  def buildDirectoryFile(project: Project): File = buildDirectoryProperty(project)
    .get
    .getAsFile

  def setBuildSubDirectory(project: Project, subDirectoryName: String): Unit = 
    val property: DirectoryProperty = buildDirectoryProperty(project)
    property.set(property.get.dir(subDirectoryName))
