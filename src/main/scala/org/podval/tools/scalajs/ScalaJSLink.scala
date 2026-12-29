package org.podval.tools.scalajs

import org.podval.tools.build.Output
import org.podval.tools.nonjvm.Link
import org.podval.tools.util.Files
import org.scalajs.jsenv.Input
import org.scalajs.linker.{PathIRContainer, PathOutputDirectory, StandardImpl}
import org.scalajs.linker.interface.{IRContainer, IRFile, IRFileCache, LinkingException, Report, Semantics, StandardConfig,
  ESVersion as ESVersionSJS, ModuleInitializer as ModuleInitializerSJS, ModuleKind as ModuleKindSJS, ModuleSplitStyle as ModuleSplitStyleSJS}
import org.scalajs.testing.adapter.TestAdapterInitializer
import scala.concurrent.Await
import java.io.File
import java.nio.file.Path
import scala.concurrent.duration.Duration
import scala.concurrent.ExecutionContext.Implicits.global

final class ScalaJSLink(
  val jsDirectory: File,
  reportBinFile: File,
  reportTextFile: File,
  settings: LinkerSettings,
  runtimeClasspath: Seq[File],
  moduleInitializers: Option[Seq[ModuleInitializer]],
  isTest: Boolean,
  prettyPrint: Boolean,
  irCacheService: Option[ScalaJSIRCacheService] = None,
  cacheKey: String = "default",
  output: Output
) extends ScalaJSBuild(output) with Link[ScalaJSBackend.type]:
  def useWebAssembly: Boolean = settings.useWebAssembly
  private def moduleKind: ModuleKind = settings.moduleKind
  private def useJSPI: Boolean = settings.useJSPI
  private def optimization: Optimization = settings.optimization
  private def moduleSplitStyle: ModuleSplitStyle = settings.moduleSplitStyle
  private def esVersion: ESVersion = settings.esVersion
  private def smallModulesFor: List[String] = settings.smallModulesFor
  private def minify: Boolean = settings.minify
  def module(jsEnvKind: JSEnvKind): (Report.Module, Path, Input) = ScalaJSLink.module(
    jsEnvKind = jsEnvKind,
    moduleKind = moduleKind,
    reportBinFile = reportBinFile,
    jsDirectory = jsDirectory,
    abort = abort
  )

  private def moduleKindSJS: ModuleKindSJS = ScalaJSLink.moduleKindSJS(moduleKind)

  override def link(): Unit =
    val semantics: Semantics =
      (if optimization == Optimization.Full then Semantics.Defaults.optimized else Semantics.Defaults)
        .withProductionMode(settings.productionMode)

    val moduleSplitStyleSJS: ModuleSplitStyleSJS = moduleSplitStyle match
      case ModuleSplitStyle.FewestModules   => ModuleSplitStyleSJS.FewestModules
      case ModuleSplitStyle.SmallestModules => ModuleSplitStyleSJS.SmallestModules
      case ModuleSplitStyle.SmallModulesFor => ModuleSplitStyleSJS.SmallModulesFor(smallModulesFor)

    val esVersionSJS: ESVersionSJS = esVersion match
      case ESVersion.ES2015 => ESVersionSJS.ES2015
      case ESVersion.ES2016 => ESVersionSJS.ES2016
      case ESVersion.ES2017 => ESVersionSJS.ES2017
      case ESVersion.ES2018 => ESVersionSJS.ES2018
      case ESVersion.ES2019 => ESVersionSJS.ES2019
      case ESVersion.ES2020 => ESVersionSJS.ES2020
      case ESVersion.ES2021 => ESVersionSJS.ES2021
      case ESVersion.ES2022 => ESVersionSJS.ES2022
      case ESVersion.ES2023 => ESVersionSJS.ES2023
      case ESVersion.ES2024 => ESVersionSJS.ES2024
      case ESVersion.ES2025 => ESVersionSJS.ES2025
      case ESVersion.ES2026 => ESVersionSJS.ES2026

    val linkerConfig: StandardConfig = StandardConfig()
      .withCheckIR(settings.checkIR)
      .withSemantics(semantics)
      .withModuleKind(moduleKindSJS)
      .withMinify(minify)
      .withModuleSplitStyle(moduleSplitStyleSJS)
      .withESFeatures(_
        .withESVersion(esVersionSJS)
        .withUseWebAssembly(useWebAssembly)
      )
      .withWasmFeatures(_.withUseJSPI(useJSPI))
      .withSourceMap(settings.sourceMap)
      .withJSHeader(settings.jsHeader)
      .withPrettyPrint(prettyPrint)

    val moduleInitializersSJS: Seq[ModuleInitializerSJS] = moduleInitializers
      .map(_.map(ScalaJSLink.toSJS))
      .orElse:
        // Tests use fixed entry point.
        if !isTest then None else Some(Seq(ModuleInitializerSJS.mainMethod(
            TestAdapterInitializer.ModuleClassName,
            TestAdapterInitializer.MainMethodName
        )))
      .getOrElse(Seq.empty) 

    debug(
      s"""\n
         |JSDirectory = $jsDirectory
         |reportFile = $reportTextFile
         |moduleInitializers = ${moduleInitializersSJS.map(ModuleInitializerSJS.fingerprint).mkString(", ")}
         |linkerConfig = $linkerConfig
         |""".stripMargin
    )

    jsDirectory.mkdirs()

    try
      val irCache: IRFileCache.Cache = irCacheService match
        case Some(service) =>
          service.cacheFor[IRFileCache.Cache](
            key = cacheKey,
            createIrFileCache = () => StandardImpl.irFileCache(),
            newCache = (raw: AnyRef) => raw.asInstanceOf[IRFileCache].newCache,
            freeCache = _.free()
          )
        case None =>
          StandardImpl.irFileCache().newCache
      val report: Report = Await.result(atMost = Duration.Inf, awaitable = PathIRContainer
        .fromClasspath(runtimeClasspath.map(_.toPath))
        .map(_._1)
        .flatMap((irContainers: Seq[IRContainer]) => irCache.cached(irContainers))
        .flatMap((irFiles: Seq[IRFile]) => StandardImpl.linker(linkerConfig).link(
          irFiles = irFiles,
          moduleInitializers = moduleInitializersSJS,
          output = PathOutputDirectory(jsDirectory.toPath),
          logger = backendLogger
        ))
      )

      Files.write(reportTextFile, report.toString)
      Files.writeBytes(reportBinFile, Report.serialize(report))
    catch
      case e: LinkingException =>
        abort(s"ScalaJS link error: ${e.getMessage}")

object ScalaJSLink:
  def moduleKindSJS(moduleKind: ModuleKind): ModuleKindSJS = moduleKind match
    case ModuleKind.NoModule       => ModuleKindSJS.NoModule
    case ModuleKind.ESModule       => ModuleKindSJS.ESModule
    case ModuleKind.CommonJSModule => ModuleKindSJS.CommonJSModule

  def module(
    jsEnvKind: JSEnvKind,
    moduleKind: ModuleKind,
    reportBinFile: File,
    jsDirectory: File,
    abort: String => Nothing
  ): (Report.Module, Path, Input) =
    if jsEnvKind == JSEnvKind.JSDOMNodeJS && moduleKind != ModuleKind.NoModule then
      abort(s"`jsEnv = 'Node.js+DOM'` requires `moduleKind = 'NoModule'`")

    val module: Report.Module = Report
      .deserialize(Files.readBytes(reportBinFile))
      .get
      .publicModules
      .find(_.moduleID == "main")
      .getOrElse(abort(s"Linking report does not have a module named 'main'. See $reportBinFile."))

    given CanEqual[ModuleKindSJS, ModuleKindSJS] = CanEqual.derived
    val moduleKindSJS: ModuleKindSJS = ScalaJSLink.moduleKindSJS(moduleKind)

    require(
      moduleKindSJS == module.moduleKind,
      s"moduleKind discrepancy: $moduleKind != ${module.moduleKind}"
    )

    val path: Path = Files.file(
      directory = jsDirectory,
      segments = module.moduleFileName
    ).toPath

    val path2input: Path => Input = moduleKind match
      case ModuleKind.NoModule       => Input.Script
      case ModuleKind.ESModule       => Input.ESModule
      case ModuleKind.CommonJSModule => Input.CommonJSModule

    (module, path, path2input(path))

  private def toSJS(moduleInitializer: ModuleInitializer): ModuleInitializerSJS =
    val clazz: String = moduleInitializer.className
    val method: String = moduleInitializer.mainMethodName.getOrElse("main")
    val result: ModuleInitializerSJS =
      if moduleInitializer.mainMethodHasArgs
      then ModuleInitializerSJS.mainMethodWithArgs(clazz, method)
      else ModuleInitializerSJS.mainMethod(clazz, method)
    result.withModuleID(moduleInitializer.moduleId)
