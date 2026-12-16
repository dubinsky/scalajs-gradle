package org.podval.tools.nonjvm

import org.gradle.api.DefaultTask
import org.gradle.api.tasks.{CacheableTask, TaskAction, TaskProvider}
import org.gradle.work.DisableCachingByDefault
import org.podval.tools.build.{Backend, OutputTask, PluginClasspath, RunnerTask, TestEnvironment, TestTask}
import scala.reflect.ClassTag

trait RunTask[B <: NonJvmBackend, L <: LinkTask[B] : ClassTag] extends Backend.Task[B]
  with OutputTask
  with PluginClasspath:

  protected def run: Run[B]

  // The configuration cache cannot serialize a Task, and Property.set unwraps a TaskProvider into one.
  // Subclasses copy the link outputs they need. Reading dependsOn during the task action fails on Gradle 10.
  def acceptLinkTask(provider: TaskProvider[L]): Unit

  // Groovy `linkTask = tasks.named(...)` calls this.
  // dependsOn orders the work. acceptLinkTask copies the outputs.
  def setLinkTask(provider: TaskProvider[L]): Unit =
    dependsOn(provider)
    acceptLinkTask(provider)

object RunTask:
  @DisableCachingByDefault(because = "Runs the linked program.")
  abstract class Main[B <: NonJvmBackend, L <: LinkTask.Main[B] : ClassTag] extends DefaultTask with RunTask[B, L] with RunnerTask:
    @TaskAction final def execute(): Unit =
      addPluginClasspath()
      run.run(runner)

  @CacheableTask
  abstract class Test[B <: NonJvmBackend, L <: LinkTask.Test[B] : ClassTag] extends TestTask[B] with RunTask[B, L]:
    final override protected def testEnvironmentCreator: TestEnvironment.Creator[B] = run
