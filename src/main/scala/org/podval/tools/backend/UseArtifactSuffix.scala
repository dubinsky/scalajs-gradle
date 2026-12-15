package org.podval.tools.backend

import org.gradle.api.Project
import org.gradle.api.provider.Property
import org.podval.tools.util.{Extensions, Projects}

// Created on a mixed project, under the same extension name as BackendExtension.
// A mixed project has no single backend, so it does not get BackendExtension.
// Backend projects inherit this value unless their own build script sets one.
abstract class UseArtifactSuffix:
  def getUseArtifactSuffix: Property[Boolean]

object UseArtifactSuffix:
  def create(project: Project): UseArtifactSuffix =
    val extension: UseArtifactSuffix = Extensions.create(
      project,
      BackendExtension.extensionName,
      classOf[UseArtifactSuffix]
    )
    prepare(project, extension.getUseArtifactSuffix)
    extension

  // convention() replaces the default and leaves an explicit value in place,
  // so a backend project's own assignment wins over the mixed project.
  // The parent property is a provider. Do not .get it here: the parent's build
  // script and afterEvaluate still have to run. finalizeValueOnRead locks the
  // child when the jar listener reads it. The publication listener reads that
  // finalized value.
  def prepare(project: Project, property: Property[Boolean]): Unit =
    property.convention(true)
    Projects.parent(project).foreach: parent =>
      Extensions.findByType(parent, classOf[UseArtifactSuffix]).foreach: parentExtension =>
        property.convention(parentExtension.getUseArtifactSuffix)
    property.finalizeValueOnRead()
