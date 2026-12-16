package org.podval.tools.scalanative

import org.gradle.api.file.{DirectoryProperty, RegularFileProperty}
import org.gradle.api.tasks.{CacheableTask, InputDirectory, InputFile, PathSensitive, PathSensitivity, TaskProvider}
import org.gradle.work.DisableCachingByDefault
import org.podval.tools.nonjvm.RunTask
import org.podval.tools.util.Files
import scala.reflect.ClassTag
import java.io.File

trait ScalaNativeRunTask[L <: ScalaNativeLinkTask : ClassTag] extends RunTask[ScalaNativeBackend.type, L]:
  // The link task writes the binary's file name here. The path does not load the native toolchain.
  @InputFile
  @PathSensitive(PathSensitivity.RELATIVE)
  def getBinaryPathFile: RegularFileProperty

  // The file name does not change when the binary does. The directory contents do.
  @InputDirectory
  @PathSensitive(PathSensitivity.RELATIVE)
  def getLinkedNativeDirectory: DirectoryProperty

  final override def acceptLinkTask(provider: TaskProvider[L]): Unit =
    val link: L = provider.get
    getBinaryPathFile.set(File(link.getNativeDirectory, "binary-path.txt"))
    getLinkedNativeDirectory.set(link.getNativeDirectory)

  final override protected def run: ScalaNativeRun =
    val pathFile: File = getBinaryPathFile.get.getAsFile
    val binary: File = File(pathFile.getParentFile, Files.read(pathFile).mkString.trim)
    ScalaNativeRun(
      binaryTestFile = binary,
      output = output
    )

object ScalaNativeRunTask:
  @DisableCachingByDefault(because = "Runs the linked native binary.")
  abstract class Main extends RunTask.Main[ScalaNativeBackend.type, ScalaNativeLinkTask.Main] with ScalaNativeRunTask[ScalaNativeLinkTask.Main]

  @CacheableTask
  abstract class Test extends RunTask.Test[ScalaNativeBackend.type, ScalaNativeLinkTask.Test] with ScalaNativeRunTask[ScalaNativeLinkTask.Test]
