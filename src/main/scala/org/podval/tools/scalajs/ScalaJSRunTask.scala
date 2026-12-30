package org.podval.tools.scalajs

import org.gradle.api.{Project, Transformer}
import org.gradle.api.file.{Directory, DirectoryProperty, RegularFile, RegularFileProperty}
import org.gradle.api.provider.{ListProperty, MapProperty, Property, Provider}
import org.gradle.api.tasks.{CacheableTask, Input, InputDirectory, InputFile, Optional, PathSensitive, PathSensitivity, TaskProvider}
import org.gradle.work.DisableCachingByDefault
import org.podval.tools.node.NodeProjectTask
import org.podval.tools.nonjvm.RunTask
import org.podval.tools.util.Tasks
import scala.jdk.CollectionConverters.{ListHasAsScala, MapHasAsScala}

trait ScalaJSRunTask[L <: ScalaJSLinkTask] extends RunTask[ScalaJSBackend.type, L] with NodeProjectTask:
  @Input def getJsEnv: Property[String]

  @Input @Optional def getNodeArgs: ListProperty[String]
  getNodeArgs.convention(java.util.List.of())

  protected def runEnvironment: Map[String, String] = Map.empty

  // Wired from the link task. The run task does not keep that task.
  @Input def getLinkedModuleKind: Property[String]

  @Input def getLinkedUseWebAssembly: Property[Boolean]

  @InputDirectory
  @PathSensitive(PathSensitivity.RELATIVE)
  def getLinkedJsDirectory: DirectoryProperty

  @InputFile
  @PathSensitive(PathSensitivity.RELATIVE)
  def getLinkedReportBin: RegularFileProperty

  final override def acceptLinkTask(provider: TaskProvider[L]): Unit =
    getLinkedModuleKind.set(provider.flatMap(ScalaJSRunTask.ModuleKindExtractor))
    getLinkedUseWebAssembly.set(provider.flatMap(ScalaJSRunTask.UseWebAssemblyExtractor))
    getLinkedJsDirectory.set(provider.flatMap(ScalaJSRunTask.JsDirectoryExtractor))
    getLinkedReportBin.set(provider.flatMap(ScalaJSRunTask.ReportBinExtractor))
    // Register this consumer's jsEnv lazily on the link task without overwriting other consumers,
    // and unregister any previously attached link task when linkTask is reassigned.
    ScalaJSLinkTask.attachConsumerJsEnv(getProject, getPath, provider.getName, getJsEnv)

  final override protected def run: ScalaJSRun = ScalaJSRun(
    jsEnvKind = JSEnvKind(getJsEnv),
    nodeProject = nodeProject,
    jsDirectory = getLinkedJsDirectory.get.getAsFile,
    reportBinFile = getLinkedReportBin.get.getAsFile,
    moduleKind = ModuleKind(getLinkedModuleKind),
    useWebAssembly = ScalaJSOptions.useWebAssembly(getLinkedUseWebAssembly),
    environment = runEnvironment,
    nodeArgs = getNodeArgs.get.asScala.toList,
    output = output
  )

object ScalaJSRunTask:
  // Named Transformers so Gradle's configuration cache can reload lazy flatMap providers on reuse.
  private object ModuleKindExtractor extends Transformer[Provider[String], ScalaJSLinkTask]:
    override def transform(link: ScalaJSLinkTask): Provider[String] = link.getModuleKind

  private object UseWebAssemblyExtractor extends Transformer[Provider[Boolean], ScalaJSLinkTask]:
    override def transform(link: ScalaJSLinkTask): Provider[Boolean] = link.getUseWebAssembly

  private object JsDirectoryExtractor extends Transformer[Provider[Directory], ScalaJSLinkTask]:
    override def transform(link: ScalaJSLinkTask): Provider[Directory] = link.getJsDirectory

  private object ReportBinExtractor extends Transformer[Provider[RegularFile], ScalaJSLinkTask]:
    override def transform(link: ScalaJSLinkTask): Provider[RegularFile] = link.getReportBinFile

  def configureTasks(project: Project): Unit = Tasks.configureEach(
    project,
    classOf[ScalaJSRunTask[?]],
    (task: ScalaJSRunTask[?]) => JSEnvKind.convention(task.getJsEnv, project.getProviders)
  )

  @DisableCachingByDefault(because = "Runs the linked JavaScript.")
  abstract class Main extends RunTask.Main[ScalaJSBackend.type, ScalaJSLinkTask.Main] with ScalaJSRunTask[ScalaJSLinkTask.Main]:
    @Input @Optional def getEnvironment: MapProperty[String, String]
    getEnvironment.convention(java.util.Map.of())

    override protected def runEnvironment: Map[String, String] = getEnvironment.get.asScala.toMap

  @CacheableTask
  abstract class Test extends RunTask.Test[ScalaJSBackend.type, ScalaJSLinkTask.Test] with ScalaJSRunTask[ScalaJSLinkTask.Test]
