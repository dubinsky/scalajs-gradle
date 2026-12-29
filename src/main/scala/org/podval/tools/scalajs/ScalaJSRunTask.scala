package org.podval.tools.scalajs

import org.gradle.api.Project
import org.gradle.api.file.{DirectoryProperty, RegularFileProperty}
import org.gradle.api.provider.Property
import org.gradle.api.tasks.{CacheableTask, Input, InputDirectory, InputFile, PathSensitive, PathSensitivity, TaskProvider}
import org.gradle.work.DisableCachingByDefault
import org.podval.tools.node.NodeProjectTask
import org.podval.tools.nonjvm.RunTask
import org.podval.tools.util.Tasks
import scala.reflect.ClassTag

trait ScalaJSRunTask[L <: ScalaJSLinkTask : ClassTag] extends RunTask[ScalaJSBackend.type, L] with NodeProjectTask:
  @Input def getJsEnv: Property[String]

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
    getLinkedModuleKind.set(provider.flatMap((link: L) => link.getModuleKind))
    getLinkedUseWebAssembly.set(provider.flatMap((link: L) => link.getUseWebAssembly))
    getLinkedJsDirectory.fileProvider(provider.map((link: L) => link.getJSDirectory))
    getLinkedReportBin.fileProvider(provider.map((link: L) => link.getReportBinFile))
    // Register this consumer's jsEnv lazily on the link task without overwriting other consumers,
    // so Node.js+DOM with a module kind other than NoModule fails at link time.
    ScalaJSLinkTask.consumerJsEnvs(getProject, provider.getName).add(getJsEnv)

  final override protected def run: ScalaJSRun = ScalaJSRun(
    jsEnvKind = JSEnvKind(getJsEnv),
    nodeProject = nodeProject,
    jsDirectory = getLinkedJsDirectory.get.getAsFile,
    reportBinFile = getLinkedReportBin.get.getAsFile,
    moduleKind = ModuleKind(getLinkedModuleKind),
    useWebAssembly = UseWebAssembly(getLinkedUseWebAssembly),
    output = output
  )

object ScalaJSRunTask:
  def configureTasks(project: Project): Unit = Tasks.configureEach(
    project,
    classOf[ScalaJSRunTask[?]],
    (task: ScalaJSRunTask[?]) => JSEnvKind.convention(task.getJsEnv, project.getProviders)
  )

  @DisableCachingByDefault(because = "Runs the linked JavaScript.")
  abstract class Main extends RunTask.Main[ScalaJSBackend.type, ScalaJSLinkTask.Main] with ScalaJSRunTask[ScalaJSLinkTask.Main]

  @CacheableTask
  abstract class Test extends RunTask.Test[ScalaJSBackend.type, ScalaJSLinkTask.Test] with ScalaJSRunTask[ScalaJSLinkTask.Test]
