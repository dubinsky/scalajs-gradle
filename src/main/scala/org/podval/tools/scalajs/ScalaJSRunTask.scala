package org.podval.tools.scalajs

import org.gradle.api.Project
import org.gradle.api.provider.Property
import org.gradle.api.tasks.{CacheableTask, Input}
import org.gradle.work.DisableCachingByDefault
import org.podval.tools.node.NodeProjectTask
import org.podval.tools.nonjvm.RunTask
import org.podval.tools.util.Tasks
import scala.reflect.ClassTag

trait ScalaJSRunTask[L <: ScalaJSLinkTask : ClassTag] extends RunTask[ScalaJSBackend.type, L] with NodeProjectTask:
  @Input def getJsEnv: Property[String]

  final override protected def run: ScalaJSRun = ScalaJSRun(
    jsEnvKind = JSEnvKind(getJsEnv),
    nodeProject = nodeProject,
    link = linkTask.link,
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
