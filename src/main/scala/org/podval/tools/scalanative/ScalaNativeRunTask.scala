package org.podval.tools.scalanative

import org.gradle.api.file.RegularFileProperty
import org.gradle.api.tasks.{CacheableTask, InputFile, PathSensitive, PathSensitivity, TaskProvider}
import org.gradle.work.DisableCachingByDefault
import org.podval.tools.nonjvm.RunTask
import scala.reflect.ClassTag

trait ScalaNativeRunTask[L <: ScalaNativeLinkTask : ClassTag] extends RunTask[ScalaNativeBackend.type, L]:
  @InputFile
  @PathSensitive(PathSensitivity.RELATIVE)
  def getLinkedBinary: RegularFileProperty

  final override def acceptLinkTask(provider: TaskProvider[L]): Unit =
    getLinkedBinary.fileProvider(provider.map((link: L) => link.getOutputFile))

  final override protected def run: ScalaNativeRun =
    ScalaNativeRun(
      binaryTestFile = getLinkedBinary.get.getAsFile,
      output = output
    )

object ScalaNativeRunTask:
  @DisableCachingByDefault(because = "Runs the linked native binary.")
  abstract class Main extends RunTask.Main[ScalaNativeBackend.type, ScalaNativeLinkTask.Main] with ScalaNativeRunTask[ScalaNativeLinkTask.Main]

  @CacheableTask
  abstract class Test extends RunTask.Test[ScalaNativeBackend.type, ScalaNativeLinkTask.Test] with ScalaNativeRunTask[ScalaNativeLinkTask.Test]
