package org.podval.tools.backend

import org.gradle.api.{Action, Project, Task}
import org.gradle.api.file.SourceDirectorySet
import org.gradle.api.tasks.bundling.AbstractArchiveTask
import org.gradle.api.tasks.SourceTask
import org.gradle.language.jvm.tasks.ProcessResources
import org.podval.tools.util.{Configurations, Tasks}
import scala.jdk.CollectionConverters.SetHasAsScala
import java.io.File

// IntelliJ imports every Gradle source directory as a content root.
// Adding a shared sibling's directories during configuration makes those roots appear twice.
// The directories are attached in doFirst, after import, and the add is idempotent.
object IntelliJSharedSources:
  final case class Attachment(
    sourceSetName: String,
    resources: Boolean,
    directories: Seq[File]
  )

  def directories(directorySet: SourceDirectorySet): Seq[File] =
    directorySet.getSrcDirs.asScala.toSeq

  def defer(
    project: Project,
    shared: Project,
    attachments: Seq[Attachment]
  ): Unit =
    Configurations.addDependency(project, Configurations.implementationName(project), shared)

    // Register on disjoint task types: AbstractArchiveTask extends AbstractCopyTask, so registering
    // on both would fire doFirst twice and attach raw resources directly to jar.
    Set(
      classOf[SourceTask],
      classOf[ProcessResources],
      classOf[AbstractArchiveTask]
    )
      .foreach(Tasks.configureEach(
        project,
        _,
        // The task action must be an Action, not a lambda.
        _.doFirst(new Action[Task]:
          override def execute(task: Task): Unit = attachToTask(task, attachments)
        )
      ))

  private def isSourcesArchive(archive: AbstractArchiveTask): Boolean =
    archive.getName.toLowerCase.contains("sources")

  private def attachToTask(task: Task, attachments: Seq[Attachment]): Unit =
    // Gradle names the test sources archive `testSourcesJar`, which does not contain `Test`.
    val sourceSetName: String =
      if task.getName.startsWith("test") || task.getName.contains("Test") then "test" else "main"
    attachments.filter(_.sourceSetName == sourceSetName).foreach: attachment =>
      if attachment.resources then
        task match
          case process: ProcessResources => attachment.directories.foreach(process.from(_))
          case archive: AbstractArchiveTask if isSourcesArchive(archive) =>
            attachment.directories.foreach(archive.from(_))
          case _ => ()
      else
        task match
          case source: SourceTask => attachment.directories.foreach(directory => source.source(directory))
          case archive: AbstractArchiveTask if isSourcesArchive(archive) =>
            attachment.directories.foreach(archive.from(_))
          case _ => ()
