package org.podval.tools.scalajs

import org.gradle.api.{NamedDomainObjectContainer, Project}
import org.gradle.api.provider.{ListProperty, Property}
import org.gradle.api.tasks.{CacheableTask, Input, Nested, Optional, OutputDirectory, OutputFile}
import org.podval.tools.nonjvm.LinkTask
import org.podval.tools.util.Tasks
import java.io.File
import scala.jdk.CollectionConverters.{ListHasAsScala, SeqHasAsJava, SetHasAsScala}

trait ScalaJSLinkTask extends LinkTask[ScalaJSBackend.type]:
  def moduleInitializers: Option[Seq[ModuleInitializer]]

  @Input @Optional def getPrettyPrint: Property[Boolean]

  @Input def getModuleKind: Property[String]

  @Input def getModuleSplitStyle: Property[String]

  @Input def getSmallModulesFor: ListProperty[String]
  getSmallModulesFor.convention(List.empty.asJava)

  @Input def getOptimization: Property[String]

  @Input def getUseWebAssembly: Property[Boolean]

  @Input def getUseJSPI: Property[Boolean]

  @Input def getMinify: Property[Boolean]

  @Input def getEsVersion: Property[String]

  @OutputDirectory final def getJSDirectory: File = outputFile("js")
  @OutputFile final def getReportTextFile: File = outputFile("linking-report.txt")
  @OutputFile final def getReportBinFile : File = outputFile("linking-report.bin")

  final override def link: ScalaJSLink = ScalaJSLink(
    jsDirectory = getJSDirectory,
    reportBinFile = getReportBinFile,
    reportTextFile = getReportTextFile,
    settings = LinkerSettings(
      moduleKind = ModuleKind(getModuleKind),
      useWebAssembly = UseWebAssembly(getUseWebAssembly),
      useJSPI = UseJSPI(getUseJSPI),
      optimization = Optimization(getOptimization),
      moduleSplitStyle = ModuleSplitStyle(getModuleSplitStyle),
      esVersion = ESVersion(getEsVersion),
      smallModulesFor = getSmallModulesFor.get.asScala.toList,
      minify = Minify(getMinify)
    ),
    moduleInitializers = moduleInitializers,
    isTest = isTest,
    prettyPrint = getPrettyPrint.getOrElse(false),
    runtimeClasspath = runtimeClasspath,
    output = output
  )

object ScalaJSLinkTask:
  def configureTasks(project: Project): Unit =
    val providers = project.getProviders
    Tasks.configureEach(
      project,
      classOf[ScalaJSLinkTask],
      (task: ScalaJSLinkTask) =>
        ModuleKind.convention(task.getModuleKind, providers)
        ModuleSplitStyle.convention(task.getModuleSplitStyle, providers)
        Optimization.convention(task.getOptimization, providers)
        UseWebAssembly.convention(task.getUseWebAssembly, providers)
        UseJSPI.convention(task.getUseJSPI, providers)
        Minify.convention(task.getMinify, providers)
        ESVersion.convention(task.getEsVersion, providers)
    )

  @CacheableTask
  abstract class Main extends LinkTask.Main[ScalaJSBackend.type] with ScalaJSLinkTask:
    @Nested def getModuleInitializers: NamedDomainObjectContainer[ModuleInitializerProperties]
    final override def moduleInitializers: Option[Seq[ModuleInitializer]] =
      Some(getModuleInitializers.asScala.toSeq.map(_.toModuleInitializer))

  @CacheableTask
  abstract class Test extends LinkTask.Test[ScalaJSBackend.type] with ScalaJSLinkTask:
    final override def moduleInitializers: Option[Seq[ModuleInitializer]] = None
