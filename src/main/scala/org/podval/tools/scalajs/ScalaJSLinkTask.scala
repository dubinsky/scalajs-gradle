package org.podval.tools.scalajs

import org.gradle.api.{NamedDomainObjectContainer, Project}
import org.gradle.api.file.{DirectoryProperty, RegularFileProperty}
import org.gradle.api.provider.{ListProperty, MapProperty, Property, Provider}
import org.gradle.api.tasks.{CacheableTask, Input, Internal, Nested, OutputDirectory, OutputFile}
import org.podval.tools.nonjvm.{LinkTask, TaskOption}
import org.podval.tools.util.{Extensions, Tasks}
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import scala.jdk.CollectionConverters.{MapHasAsScala, SeqHasAsJava, SetHasAsScala}

trait ScalaJSLinkTask extends LinkTask[ScalaJSBackend.type]:
  def moduleInitializers: Option[Seq[ModuleInitializer]]

  @Input def getPrettyPrint: Property[Boolean]

  @Input def getSourceMap: Property[Boolean]

  @Input def getCheckIR: Property[Boolean]

  @Input def getJsHeader: Property[String]

  @Input def getProductionMode: Property[Boolean]

  @Input def getModuleKind: Property[String]

  @Input def getModuleSplitStyle: Property[String]

  @Input def getSmallModulesFor: ListProperty[String]
  getSmallModulesFor.convention(List.empty.asJava)

  @Input def getOptimization: Property[String]

  @Input def getUseWebAssembly: Property[Boolean]

  @Input def getUseJSPI: Property[Boolean]

  @Input def getMinify: Property[Boolean]

  @Input def getEsVersion: Property[String]

  // Attached run/test tasks register their jsEnv providers keyed by run task path without overwriting each other.
  // Only an incompatible combination (Node.js+DOM with moduleKind != NoModule) affects the cache key,
  // so toggling between Node.js and Node.js+DOM with NoModule reuses cached link output.
  @Internal def getConsumerJsEnvs: MapProperty[String, String]

  private def hasDomConsumer: Boolean =
    getConsumerJsEnvs.get.asScala.values.exists(_ == JSEnvKind.JSDOMNodeJS.name)

  @Input final def getHasInvalidJsEnv: Boolean =
    hasDomConsumer && ModuleKind(getModuleKind) != ModuleKind.NoModule

  @Internal def getIrCacheService: Property[ScalaJSIRCacheService]

  // Declarative Provider[Directory] / Provider[RegularFile] outputs for downstream tasks.
  @OutputDirectory def getJsDirectory: DirectoryProperty
  @OutputFile def getReportTextFile: RegularFileProperty
  @OutputFile def getReportBinFile: RegularFileProperty

  // Legacy File accessor kept for backwards compatibility (e.g., `link.JSDirectory`).
  @Internal final def getJSDirectory: File = getJsDirectory.get.getAsFile

  final override def link: ScalaJSLink = ScalaJSLink(
    jsDirectory = getJSDirectory,
    reportBinFile = getReportBinFile.get.getAsFile,
    reportTextFile = getReportTextFile.get.getAsFile,
    settings = LinkerSettings(
      moduleKind = ModuleKind(getModuleKind),
      useWebAssembly = ScalaJSOptions.useWebAssembly(getUseWebAssembly),
      useJSPI = ScalaJSOptions.useJSPI(getUseJSPI),
      optimization = Optimization(getOptimization),
      moduleSplitStyle = ModuleSplitStyle(getModuleSplitStyle),
      esVersion = ESVersion(getEsVersion),
      smallModulesFor = ScalaJSOptions.smallModulesFor(getSmallModulesFor),
      minify = ScalaJSOptions.minify(getMinify),
      sourceMap = ScalaJSOptions.sourceMap(getSourceMap),
      checkIR = ScalaJSOptions.checkIR(getCheckIR),
      jsHeader = ScalaJSOptions.jsHeader(getJsHeader),
      productionMode = ScalaJSOptions.productionMode(getProductionMode),
      jsEnv = if hasDomConsumer then JSEnvKind.JSDOMNodeJS else JSEnvKind.NodeJS
    ),
    moduleInitializers = moduleInitializers,
    isTest = isTest,
    prettyPrint = ScalaJSOptions.prettyPrint(getPrettyPrint),
    runtimeClasspath = runtimeClasspath,
    irCacheService = Option(getIrCacheService.getOrNull),
    cacheKey = getPath,
    output = output
  )

object ScalaJSLinkTask:
  // Per-project registry of link task name -> consumer jsEnv MapProperty, stored as a project
  // extension so its lifetime ends with the project. Kept off project.ext so run/test tasks can
  // register and unregister lazily without calling TaskProvider.configure inside another task's
  // configure action.
  private val consumerRegistryName: String = "org.podval.tools.scalajs.consumerJsEnvs"

  private final class ConsumerRegistry(project: Project):
    private val byLinkTask = new ConcurrentHashMap[String, MapProperty[String, String]]
    private val byLinkProviders = new ConcurrentHashMap[String, ConcurrentHashMap[String, Provider[String]]]
    private val attachedLink = new ConcurrentHashMap[String, String]

    def forLinkTask(linkTaskName: String): MapProperty[String, String] =
      byLinkTask.computeIfAbsent(linkTaskName, _ => project.getObjects.mapProperty(classOf[String], classOf[String]))

    def attach(runTaskPath: String, linkTaskName: String, jsEnv: Provider[String]): Unit = synchronized:
      val previous: String = attachedLink.put(runTaskPath, linkTaskName)
      if previous != null && previous != linkTaskName then
        val prevProviders = byLinkProviders.get(previous)
        if prevProviders != null then
          prevProviders.remove(runTaskPath)
          rebuild(previous)
      byLinkProviders
        .computeIfAbsent(linkTaskName, _ => new ConcurrentHashMap)
        .put(runTaskPath, jsEnv)
      rebuild(linkTaskName)

    private def rebuild(linkTaskName: String): Unit =
      val mapProperty = forLinkTask(linkTaskName)
      mapProperty.set(java.util.Map.of())
      val entries = byLinkProviders.get(linkTaskName)
      if entries != null then
        entries.forEach((path, jsEnv) => mapProperty.put(path, jsEnv))

  private def consumerRegistry(project: Project): ConsumerRegistry =
    Option(project.getExtensions.findByName(consumerRegistryName)) match
      case Some(existing) => existing.asInstanceOf[ConsumerRegistry]
      case None =>
        val created = new ConsumerRegistry(project)
        Extensions.add(project, consumerRegistryName, created)
        created

  private[scalajs] def attachConsumerJsEnv(
    project: Project,
    runTaskPath: String,
    linkTaskName: String,
    jsEnv: Provider[String]
  ): Unit =
    consumerRegistry(project).attach(runTaskPath, linkTaskName, jsEnv)

  def configureTasks(project: Project): Unit =
    val providers = project.getProviders
    val irCacheService = ScalaJSIRCacheService.register(project)
    val registry = consumerRegistry(project)
    val buildDir = project.getLayout.getBuildDirectory
    Tasks.configureEach(
      project,
      classOf[ScalaJSLinkTask],
      (task: ScalaJSLinkTask) =>
        task.getConsumerJsEnvs.convention(registry.forLinkTask(task.getName))
        task.getJsDirectory.convention(buildDir.dir(s"tmp/${task.getName}/js"))
        task.getReportTextFile.convention(buildDir.file(s"tmp/${task.getName}/linking-report.txt"))
        task.getReportBinFile.convention(buildDir.file(s"tmp/${task.getName}/linking-report.bin"))
        task.getIrCacheService.set(irCacheService)
        task.usesService(irCacheService)
        ModuleKind.convention(task.getModuleKind, providers)
        ModuleSplitStyle.convention(task.getModuleSplitStyle, providers)
        Optimization.convention(task.getOptimization, providers)
        ScalaJSOptions.useWebAssembly.convention(task.getUseWebAssembly, providers)
        ScalaJSOptions.useJSPI.convention(task.getUseJSPI, providers)
        ESVersion.convention(task.getEsVersion, providers)
        ScalaJSOptions.prettyPrint.convention(task.getPrettyPrint, providers)
        ScalaJSOptions.sourceMap.convention(task.getSourceMap, providers)
        ScalaJSOptions.jsHeader.convention(task.getJsHeader, providers)
        ScalaJSOptions.smallModulesFor.convention(task.getSmallModulesFor, providers)
        // Derived lazily from optimization so setting optimization in the build script or
        // afterEvaluate turns on checkIR, productionMode, and minify unless overridden.
        val isFullOptimization: Provider[Boolean] =
          task.getOptimization.map(TaskOption.EqualsTransformer(Optimization.Full.name))
        ScalaJSOptions.checkIR.convention(task.getCheckIR, providers, isFullOptimization)
        ScalaJSOptions.productionMode.convention(task.getProductionMode, providers, isFullOptimization)
        ScalaJSOptions.minify.convention(task.getMinify, providers, isFullOptimization)
    )

  @CacheableTask
  abstract class Main extends LinkTask.Main[ScalaJSBackend.type] with ScalaJSLinkTask:
    @Nested def getModuleInitializers: NamedDomainObjectContainer[ModuleInitializerProperties]
    final override def moduleInitializers: Option[Seq[ModuleInitializer]] =
      Some(getModuleInitializers.asScala.toSeq.map(_.toModuleInitializer))

  @CacheableTask
  abstract class Test extends LinkTask.Test[ScalaJSBackend.type] with ScalaJSLinkTask:
    final override def moduleInitializers: Option[Seq[ModuleInitializer]] = None
