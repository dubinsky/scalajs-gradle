package org.podval.tools.scalajs

import org.gradle.api.{NamedDomainObjectContainer, Project}
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.provider.{ListProperty, Property}
import org.gradle.api.tasks.{CacheableTask, Input, Internal, Nested, OutputDirectory, OutputFile}
import org.podval.tools.nonjvm.{LinkTask, Named}
import org.podval.tools.util.Tasks
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import scala.jdk.CollectionConverters.{ListHasAsScala, SeqHasAsJava, SetHasAsScala}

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

  // Attached run/test tasks register their jsEnv providers here without overwriting each other.
  // Only an incompatible combination (Node.js+DOM with moduleKind != NoModule) affects the cache key,
  // so toggling between Node.js and Node.js+DOM with NoModule reuses cached link output.
  @Internal def getConsumerJsEnvs: ListProperty[String]

  private def hasDomConsumer: Boolean =
    getConsumerJsEnvs.get.asScala.exists(_ == JSEnvKind.JSDOMNodeJS.name)

  @Input final def getHasInvalidJsEnv: Boolean =
    hasDomConsumer && ModuleKind(getModuleKind) != ModuleKind.NoModule

  @Internal def getIrCacheService: Property[ScalaJSIRCacheService]

  // Declarative Provider[Directory] output for downstream Copy/Sync tasks.
  @OutputDirectory def getJsDirectory: DirectoryProperty

  // Legacy File accessor kept for backwards compatibility (e.g., `link.JSDirectory`).
  @Internal final def getJSDirectory: File = getJsDirectory.get.getAsFile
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
      minify = Minify(getMinify),
      sourceMap = SourceMap(getSourceMap),
      checkIR = CheckIR(getCheckIR),
      jsHeader = getJsHeader.get,
      productionMode = ProductionMode(getProductionMode),
      jsEnv = if hasDomConsumer then JSEnvKind.JSDOMNodeJS else JSEnvKind.NodeJS
    ),
    moduleInitializers = moduleInitializers,
    isTest = isTest,
    prettyPrint = PrettyPrint(getPrettyPrint),
    runtimeClasspath = runtimeClasspath,
    irCacheService = Option(getIrCacheService.getOrNull),
    cacheKey = getPath,
    output = output
  )

object ScalaJSLinkTask:
  private val consumerJsEnvsKey: String = "org.podval.tools.scalajs.consumerJsEnvs"

  // Shared per-project map of link task name -> consumer jsEnv ListProperty, so run/test tasks
  // can register their jsEnv lazily without calling TaskProvider.configure inside another task's configure action.
  private[scalajs] def consumerJsEnvs(project: Project, linkTaskName: String): ListProperty[String] =
    val extra = project.getExtensions.getExtraProperties
    val map: ConcurrentHashMap[String, ListProperty[String]] =
      if extra.has(consumerJsEnvsKey) then
        extra.get(consumerJsEnvsKey).asInstanceOf[ConcurrentHashMap[String, ListProperty[String]]]
      else
        val created = new ConcurrentHashMap[String, ListProperty[String]]
        extra.set(consumerJsEnvsKey, created)
        created
    map.computeIfAbsent(linkTaskName, _ => project.getObjects.listProperty(classOf[String]))

  def configureTasks(project: Project): Unit =
    val providers = project.getProviders
    val irCacheService = ScalaJSIRCacheService.register(project)
    Tasks.configureEach(
      project,
      classOf[ScalaJSLinkTask],
      (task: ScalaJSLinkTask) =>
        task.getConsumerJsEnvs.convention(consumerJsEnvs(project, task.getName))
        task.getJsDirectory.convention(project.getLayout.getBuildDirectory.dir(s"tmp/${task.getName}/js"))
        task.getIrCacheService.set(irCacheService)
        task.usesService(irCacheService)
        ModuleKind.convention(task.getModuleKind, providers)
        ModuleSplitStyle.convention(task.getModuleSplitStyle, providers)
        Optimization.convention(task.getOptimization, providers)
        UseWebAssembly.convention(task.getUseWebAssembly, providers)
        UseJSPI.convention(task.getUseJSPI, providers)
        ESVersion.convention(task.getEsVersion, providers)
        PrettyPrint.convention(task.getPrettyPrint, providers)
        SourceMap.convention(task.getSourceMap, providers)
        JsHeader.convention(task.getJsHeader, providers)
        Named.listConvention(
          task.getSmallModulesFor,
          providers,
          gradlePropertyName = "org.podval.tools.scalajs.smallModulesFor",
          envKey = Some("SCALAJS_SMALL_MODULES_FOR")
        )
    )
    // The build script sets optimization after configureEach, including from afterEvaluate.
    // Read it in the next NotifyAfterEvaluate batch, so Full still turns on minify, checkIR,
    // and productionMode. An explicit value still wins.
    project.afterEvaluate((_: Project) =>
      project.afterEvaluate((_: Project) =>
        val evaluated = project.getProviders
        Tasks.configureEach(
          project,
          classOf[ScalaJSLinkTask],
          (task: ScalaJSLinkTask) =>
            val full = java.lang.Boolean.valueOf(task.getOptimization.get() == Optimization.Full.name)
            val fallback = evaluated.provider(() => full)
            CheckIR.convention(task.getCheckIR, evaluated, fallback)
            ProductionMode.convention(task.getProductionMode, evaluated, fallback)
            Minify.convention(task.getMinify, evaluated, fallback)
        )
      )
    )

  @CacheableTask
  abstract class Main extends LinkTask.Main[ScalaJSBackend.type] with ScalaJSLinkTask:
    @Nested def getModuleInitializers: NamedDomainObjectContainer[ModuleInitializerProperties]
    final override def moduleInitializers: Option[Seq[ModuleInitializer]] =
      Some(getModuleInitializers.asScala.toSeq.map(_.toModuleInitializer))

  @CacheableTask
  abstract class Test extends LinkTask.Test[ScalaJSBackend.type] with ScalaJSLinkTask:
    final override def moduleInitializers: Option[Seq[ModuleInitializer]] = None
