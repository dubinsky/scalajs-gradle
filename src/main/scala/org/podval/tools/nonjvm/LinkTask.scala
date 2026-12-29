package org.podval.tools.nonjvm

import org.gradle.api.{DefaultTask, Project}
import org.gradle.api.file.{ConfigurableFileCollection, DirectoryProperty}
import org.gradle.api.provider.Property
import org.gradle.api.tasks.{CacheableTask, Classpath, Input, InputFiles, Internal, SourceSet, TaskAction}
import org.podval.tools.build.{Backend, OutputTask, PluginClasspath, ScalaLibrary}
import org.podval.tools.util.{Configurations, Files, Tasks}
import scala.jdk.CollectionConverters.SetHasAsScala
import java.io.File

@CacheableTask
abstract class LinkTask[B <: NonJvmBackend] extends DefaultTask
  with Backend.Task[B]
  with OutputTask
  with PluginClasspath:

  @Internal def isTest: Boolean

  @InputFiles @Classpath def getRuntimeClasspath: ConfigurableFileCollection
  final def runtimeClasspath: Seq[File] = getRuntimeClasspath.getFiles.asScala.toSeq

  @Input def getExpectedScalaVersion: Property[String]
  @Input def getExpectedScala2BinaryVersion: Property[String]

  @TaskAction final def execute(): Unit =
    ScalaLibrary.verifyClasspath(
      expectedScalaVersion = getExpectedScalaVersion.get,
      expectedScala2BinaryVersion = getExpectedScala2BinaryVersion.get,
      source = s"task '${getName}' runtimeClasspath",
      classPath = runtimeClasspath
    )
    addPluginClasspath()
    link.link()
  def link: Link[B]

  // Set at configuration time. Output paths are derived from this during the task action.
  @Internal def getBuildDirectory: DirectoryProperty
  final protected def outputDirectory: File = Files.file(getBuildDirectory.getAsFile.get, "tmp", getName)
  final protected def outputFile(name: String): File = File(outputDirectory, name)

object LinkTask:
  def configureTasks(project: Project): Unit = Tasks.configureEach(
    project,
    classOf[LinkTask[?]],
    (task: LinkTask[?]) =>
      val sourceSet: SourceSet = Configurations.sourceSet(project, task.isTest)
      task.dependsOn(project.getTasks.named(sourceSet.getClassesTaskName))
      task.getRuntimeClasspath.setFrom(sourceSet.getRuntimeClasspath)
      task.getBuildDirectory.set(project.getLayout.getBuildDirectory)
  )

  @CacheableTask
  abstract class Main[B <: NonJvmBackend] extends LinkTask[B]:
    final override def isTest: Boolean = false

  @CacheableTask
  abstract class Test[B <: NonJvmBackend] extends LinkTask[B]:
    final override def isTest: Boolean = true
