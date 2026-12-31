package org.podval.tools.backend

import org.gradle.api.{Action, Project, Task}
import org.gradle.api.file.{FileCollection, SourceDirectorySet}
import org.gradle.api.tasks.bundling.AbstractArchiveTask
import org.gradle.api.tasks.SourceTask
import org.gradle.language.jvm.tasks.ProcessResources
import org.podval.tools.util.{Configurations, Tasks}
import scala.jdk.CollectionConverters.*
import java.io.File

// IntelliJ imports every Gradle source directory as a content root.
// Adding a shared sibling's directories to the source set during configuration makes those roots appear twice.
// The directories stay off the source set through projectsEvaluated.
// Task sources are attached during configuration so NO-SOURCE and up-to-date checks see them,
// and the same attachment runs again in doFirst. The add is idempotent.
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
    // on both would fire twice and attach raw resources directly to jar.
    Set(
      classOf[SourceTask],
      classOf[ProcessResources],
      classOf[AbstractArchiveTask]
    )
      .foreach: taskClass =>
        Tasks.configureEach(
          project,
          taskClass,
          (task: Task) =>
            // Do not read task source files here. Resolving them during configuration
            // makes a later source edit invalidate the configuration cache.
            attachToTask(task, attachments, checkExisting = false)
            // The task action must be an Action, not a lambda.
            task.doFirst(new Action[Task]:
              override def execute(task: Task): Unit = attachToTask(task, attachments, checkExisting = true)
            )
        )

  private def isSourcesArchive(archive: AbstractArchiveTask): Boolean =
    archive.getName.toLowerCase.contains("sources")

  private def attachToTask(task: Task, attachments: Seq[Attachment], checkExisting: Boolean): Unit =
    // Gradle names the test sources archive `testSourcesJar`, which does not contain `Test`.
    val sourceSetName: String =
      if task.getName.startsWith("test") || task.getName.contains("Test") then "test" else "main"
    attachments.filter(_.sourceSetName == sourceSetName).foreach: attachment =>
      if attachment.resources then
        task match
          case process: ProcessResources => attachment.directories.foreach(directory => addFrom(process, directory, checkExisting))
          case archive: AbstractArchiveTask if isSourcesArchive(archive) =>
            attachment.directories.foreach(directory => addFrom(archive, directory, checkExisting))
          case _ => ()
      else
        task match
          // compileJava is a SourceTask too. Scala directories are not Java sources,
          // and javac fails with "no source files" if those directories are its only input.
          case source: SourceTask if isScalaSourceTask(source) =>
            attachment.directories.foreach(directory => addSource(source, directory, checkExisting))
          case archive: AbstractArchiveTask if isSourcesArchive(archive) =>
            attachment.directories.foreach(directory => addFrom(archive, directory, checkExisting))
          case _ => ()

  private def isScalaSourceTask(task: SourceTask): Boolean =
    val name: String = task.getName.toLowerCase
    name.contains("scala") || name.contains("scaladoc")

  private def addSource(source: SourceTask, directory: File, checkExisting: Boolean): Unit =
    if !checkExisting || !alreadyAttached(source.getSource, directory) then source.source(directory)

  private def addFrom(task: ProcessResources, directory: File, checkExisting: Boolean): Unit =
    if !checkExisting || !alreadyAttached(task.getSource, directory) then task.from(directory)

  private def addFrom(task: AbstractArchiveTask, directory: File, checkExisting: Boolean): Unit =
    if !checkExisting || !alreadyAttached(task.getSource, directory) then task.from(directory)

  private def alreadyAttached(sources: FileCollection, directory: File): Boolean =
    val root: File = directory.getCanonicalFile
    sources.getFiles.asScala.exists: file =>
      val path = file.getCanonicalFile.toPath
      path.equals(root.toPath) || path.startsWith(root.toPath)
