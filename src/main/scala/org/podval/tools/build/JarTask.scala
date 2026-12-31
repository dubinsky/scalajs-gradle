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
        convention = jar => archiveFileName(jar, artifactSuffix)
      )
      Tasks.convention(
        task = jar,
        property = _.getArchiveAppendix,
        convention = _ => artifactSuffix
      )
  )

  // The plugin suffix is appended without a dash: [baseName][suffix]-[version]-[classifier].[extension].
  // Any other appendix keeps Gradle's default dash.
  private def archiveFileName(jar: Jar, artifactSuffix: String): String =
    val appendix: String = Option(jar.getArchiveAppendix.getOrNull).getOrElse("")
    val base: String = Option(jar.getArchiveBaseName.getOrNull).getOrElse("")
    val baseAndAppendix: String =
      if artifactSuffix.nonEmpty && appendix == artifactSuffix then base + appendix
      else if appendix.isEmpty then base
      else if base.isEmpty then appendix
      else s"$base-$appendix"
    val withVersion: String = baseAndAppendix + maybe(baseAndAppendix, jar.getArchiveVersion.getOrNull)
    val withClassifier: String = withVersion + maybe(withVersion, jar.getArchiveClassifier.getOrNull)
    val extension: Option[String] = Option(jar.getArchiveExtension.getOrNull).filter(_.nonEmpty)
    extension.fold(withClassifier)(ext => s"$withClassifier.$ext")

  private def maybe(prefix: String, value: String): String =
    Option(value).filter(_.nonEmpty) match
      case None => ""
      case Some(nonEmpty) if prefix.isEmpty => nonEmpty
      case Some(nonEmpty) => s"-$nonEmpty"
