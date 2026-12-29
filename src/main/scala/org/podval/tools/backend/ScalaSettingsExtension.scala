package org.podval.tools.backend

import org.gradle.api.initialization.{ProjectDescriptor, Settings}
import org.gradle.api.provider.Property
import java.io.File
import javax.inject.Inject
import scala.jdk.CollectionConverters.SetHasAsScala

// Configured from settings.gradle. The project plugin reads `backend` later,
// because a value in build.gradle is too late: task classes are chosen in apply().
abstract class ScalaSettingsExtension @Inject(settings: Settings):
  def getBackend: Property[String]

  // Include js, jvm, native, shared, and partial-share directories under projects
  // that are already included. Call this after those includes.
  // A project the build included itself keeps the name it already has, even if renamed.
  // Gradle setName rewrites the path: :core:js becomes :core:core-js.
  def includeBackendProjects(): Unit =
    projects(settings.getRootProject).foreach: (descriptor: ProjectDescriptor) =>
      val existingChildDirs: Set[File] = descriptor
        .getChildren
        .asScala
        .map(_.getProjectDir.getCanonicalFile)
        .toSet
      BackendLayout.projectDirectories(descriptor.getProjectDir).foreach: (directoryName: String) =>
        val childDir: File = File(descriptor.getProjectDir, directoryName).getCanonicalFile
        val path: String = ScalaSettingsExtension.childPath(descriptor.getPath, directoryName)
        if !existingChildDirs.contains(childDir) && settings.findProject(path) == null then
          settings.include(path)
          val included: ProjectDescriptor = settings.findProject(path)
          val uniqueName: String = ScalaSettingsExtension.projectName(path)
          if included.getName != uniqueName then included.setName(uniqueName)

  private def projects(descriptor: ProjectDescriptor): List[ProjectDescriptor] =
    descriptor :: descriptor.getChildren.asScala.toList.flatMap(projects)

object ScalaSettingsExtension:
  val gradleExtensionName: String = "scalaBackend"

  def childPath(parentPath: String, name: String): String =
    if parentPath == ":" then s":$name" else s"$parentPath:$name"

  // :js stays js. :core:js becomes core-js. :a:core:js becomes a-core-js.
  // The whole path is the name, so two parents that are both named core still differ.
  def projectName(path: String): String =
    path.dropWhile(_ == ':').replace(":", "-")
