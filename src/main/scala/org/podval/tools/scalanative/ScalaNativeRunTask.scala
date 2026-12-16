package org.podval.tools.scalanative

import org.gradle.api.file.RegularFileProperty
import org.gradle.api.tasks.{CacheableTask, Internal, TaskProvider}
import org.gradle.work.DisableCachingByDefault
import org.podval.tools.nonjvm.RunTask
import org.podval.tools.util.Files
import scala.reflect.ClassTag
import java.io.File

trait ScalaNativeRunTask[L <: ScalaNativeLinkTask : ClassTag] extends RunTask[ScalaNativeBackend.type, L]:
  // The link task writes this file when it links. The path does not load the native toolchain.
  @Internal def getBinaryPathFile: RegularFileProperty

  final override def acceptLinkTask(provider: TaskProvider[L]): Unit =
    val link: L = provider.get
    getBinaryPathFile.set(File(link.getNativeDirectory, "binary-path.txt"))

  final override protected def run: ScalaNativeRun = ScalaNativeRun(
    binaryTestFile = File(Files.read(getBinaryPathFile.get.getAsFile).mkString.trim),
    output = output
  )

object ScalaNativeRunTask:
  @DisableCachingByDefault(because = "Runs the linked native binary.")
  abstract class Main extends RunTask.Main[ScalaNativeBackend.type, ScalaNativeLinkTask.Main] with ScalaNativeRunTask[ScalaNativeLinkTask.Main]

  @CacheableTask
  abstract class Test extends RunTask.Test[ScalaNativeBackend.type, ScalaNativeLinkTask.Test] with ScalaNativeRunTask[ScalaNativeLinkTask.Test]
