package org.podval.tools.backend

import org.gradle.api.plugins.jvm.internal.JvmPluginServices
import org.gradle.api.plugins.scala.{ScalaPlugin, ScalaPluginExtension}
import org.gradle.api.{Plugin, Project}
import org.podval.tools.build.Backend
import org.podval.tools.jvm.JvmBackend
import org.podval.tools.util.{Extensions, Projects, Strings}
import javax.inject.Inject

final class BackendPlugin @Inject(
  project: Project,
  jvmPluginServices: JvmPluginServices
) extends WithProject(project) with Plugin[Project]:

  override def apply(project: Project): Unit =
    // Apply Scala plugin to this project.
    Projects.applyPlugin(project, classOf[ScalaPlugin])

    // Determine what type of BackendProject we have.
    val backendProject: BackendProject = MixedProject(project, jvmPluginServices)
      .orElse:
        Projects
          .parent(project)
          .flatMap(MixedProject(_, jvmPluginServices))
          .flatMap(_.findSubProject(project))
      .getOrElse:
        SingleBackendProject(
          project,
          jvmPluginServices,
          sharedProjects = Set.empty,
          backend = getBackend
        )

    // Announce the project.
    info(s"${backendProject.announcement}${if !IntelliJIdea.runningIn(project.getProviders) then "" else " [IJ]"}")

    // Configure the project.
    
    // Note: register `afterEvaluate()` *before* calling `apply()`,
    // so that `afterEvaluate()` registered by `apply()` (if any)
    // can rely on the Scala version being already set,
    // version-specific sources being already added, etc.
    backendProject.project.afterEvaluate(_ => backendProject.afterEvaluate())
    
    backendProject.apply()
    inheritParentScalaVersion()

  // A child that assigns scala.scalaVersion keeps that value. The parent property is a
  // provider: do not read it here. The parent build script and its afterEvaluate still run.
  private def inheritParentScalaVersion(): Unit =
    Projects.parent(project).foreach: parent =>
      Extensions.findByType(parent, classOf[ScalaPluginExtension]).foreach: parentExtension =>
        Extensions.findByType(project, classOf[ScalaPluginExtension]).foreach: childExtension =>
          childExtension.getScalaVersion.convention(parentExtension.getScalaVersion)
          // conventions replaces this convention with the scalaVersion Gradle property.
          // An explicit value set before the child build script survives that replacement.
          // The child build script can still assign its own scala.scalaVersion.
          project.beforeEvaluate: _ =>
            Option(parentExtension.getScalaVersion.getOrNull).filter(_.nonEmpty).foreach: parentVersion =>
              childExtension.getScalaVersion.set(parentVersion)

  // The project property, including -P, wins over the settings extension.
  private def getBackend: Backend = Projects
    .findProperty(project, Backend.property)
    .orElse:
      Extensions
        .findByType(project.getGradle, classOf[ScalaSettingsExtension])
        .map(_.getBackend.getOrNull)
        .flatMap(name => Option(name).filter(_.nonEmpty))
    .map: (backendName: String) =>
      Backend
        .parse(backendName)
        .getOrElse:
          error(mkMessage(s"unknown Scala backend '$backendName'"))
    .getOrElse:
      info(mkMessage("backend not set"))
      JvmBackend

  private def mkMessage(message: String): String =
    s"""$message;
       |to use one backend, set '${Backend.property}' (e.g. -P${Backend.property}=...)
       |or `scalaBackend.backend` in settings.gradle to one of
       |${Strings.toString(Backend.all, _.fullName)};
       |to use multiple backends, create at least one of the subprojects
       |${Strings.toString(Backend.all, _.sourceRoot)}""".stripMargin
