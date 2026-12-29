package org.podval.tools.build

import org.gradle.api.Project
import org.gradle.jvm.tasks.Jar
import org.podval.tools.util.Tasks

object JarTask:
  def configureJarTask(
    project: Project,
    artifactSuffix: String
  ): Unit = Tasks.configureEach(
    project,
    classOf[Jar],
    (jar: Jar) =>
      Tasks.conventionProvider(
        project = project,
        task = jar,
        property = _.getArchiveFileName,
        convention = noDashInFileNameBeforeAppendix
      )
      Tasks.convention(
        task = jar,
        property = _.getArchiveAppendix,
        convention = _ => artifactSuffix
      )
  )

  // The only change: no dash before the appendix.
  // [baseName][appendix]-[version]-[classifier].[extension]
  private def noDashInFileNameBeforeAppendix(jar: Jar): String =
    val baseAndAppendix: String =
      Option(jar.getArchiveBaseName.getOrNull).getOrElse("") +
      Option(jar.getArchiveAppendix.getOrNull).getOrElse("")
    val withVersion: String = baseAndAppendix + maybe(baseAndAppendix, jar.getArchiveVersion.getOrNull)
    val withClassifier: String = withVersion + maybe(withVersion, jar.getArchiveClassifier.getOrNull)
    val extension: Option[String] = Option(jar.getArchiveExtension.getOrNull).filter(_.nonEmpty)
    extension.fold(withClassifier)(ext => s"$withClassifier.$ext")

  private def maybe(prefix: String, value: String): String =
    Option(value).filter(_.nonEmpty) match
      case None => ""
      case Some(nonEmpty) if prefix.isEmpty => nonEmpty
      case Some(nonEmpty) => s"-$nonEmpty"
