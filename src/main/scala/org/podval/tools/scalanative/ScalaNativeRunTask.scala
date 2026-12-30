package org.podval.tools.scalanative

import org.gradle.api.Transformer
import org.gradle.api.file.{DirectoryProperty, RegularFile, RegularFileProperty}
import org.gradle.api.provider.{ListProperty, MapProperty, Provider}
import org.gradle.api.tasks.{CacheableTask, Input, InputFile, Internal, Optional, PathSensitive, PathSensitivity, TaskProvider}
import org.gradle.api.tasks.options.Option as CliOption
import org.gradle.work.DisableCachingByDefault
import org.podval.tools.nonjvm.RunTask
import org.podval.tools.util.Strings
import scala.jdk.CollectionConverters.{ListHasAsScala, MapHasAsScala, SeqHasAsJava}
import java.io.File

trait ScalaNativeRunTask[L <: ScalaNativeLinkTask] extends RunTask[ScalaNativeBackend.type, L]:
  @InputFile
  @PathSensitive(PathSensitivity.RELATIVE)
  def getLinkedBinary: RegularFileProperty

  protected def programArgs: Seq[String] = Seq.empty
  protected def programEnvironment: Map[String, String] = Map.empty
  protected def programWorkingDir: Option[File] = None

  final override def acceptLinkTask(provider: TaskProvider[L]): Unit =
    getLinkedBinary.set(provider.flatMap(ScalaNativeRunTask.OutputFileExtractor))

  final override protected def run: ScalaNativeRun =
    ScalaNativeRun(
      binaryTestFile = getLinkedBinary.get.getAsFile,
      args = programArgs,
      environment = programEnvironment,
      workingDir = programWorkingDir,
      output = output
    )

object ScalaNativeRunTask:
  // Named Transformer so Gradle's configuration cache can reload lazy flatMap providers on reuse.
  private object OutputFileExtractor extends Transformer[Provider[RegularFile], ScalaNativeLinkTask]:
    override def transform(link: ScalaNativeLinkTask): Provider[RegularFile] = link.getOutputFile

  @DisableCachingByDefault(because = "Runs the linked native binary.")
  abstract class Main extends RunTask.Main[ScalaNativeBackend.type, ScalaNativeLinkTask.Main] with ScalaNativeRunTask[ScalaNativeLinkTask.Main]:
    @Input @Optional def getArgs: ListProperty[String]
    getArgs.convention(java.util.List.of())

    @CliOption(option = "args", description = "Command-line arguments passed to the native executable.")
    def setArgsOption(value: String): Unit =
      getArgs.set(Strings.splitCommandLine(value).asJava)

    @Input @Optional def getEnvironment: MapProperty[String, String]
    getEnvironment.convention(java.util.Map.of())

    @Internal def getWorkingDir: DirectoryProperty

    override protected def programArgs: Seq[String] = getArgs.get.asScala.toSeq
    override protected def programEnvironment: Map[String, String] = getEnvironment.get.asScala.toMap
    override protected def programWorkingDir: Option[File] = Option(getWorkingDir.getOrNull).map(_.getAsFile)

  @CacheableTask
  abstract class Test extends RunTask.Test[ScalaNativeBackend.type, ScalaNativeLinkTask.Test] with ScalaNativeRunTask[ScalaNativeLinkTask.Test]
