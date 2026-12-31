package org.podval.tools.scalanative

import org.podval.tools.build.Output
import org.podval.tools.nonjvm.Link
import scala.scalanative.build.{Build, BuildTarget as BuildTargetN, Config, Discover, NativeConfig,
  SourceLevelDebuggingConfig, GC as GCN, LTO as LTON, Mode as ModeN, Sanitizer as SanitizerN}
import scala.scalanative.util.Scope
import java.io.File
import java.nio.file.{Files as NioFiles, Path, StandardCopyOption}

final class ScalaNativeLink(
  lto: LTO,
  gc: GC,
  optimize: Boolean,
  mode: Mode,
  multithreading: Multithreading,
  embedResources: Boolean,
  buildTarget: BuildTarget,
  sanitizer: Sanitizer,
  sourceLevelDebugging: Boolean,
  compileOptions: Seq[String],
  linkingOptions: Seq[String],
  baseDir: Path,
  projectName: String,
  mainClass: Option[String],
  isTest: Boolean,
  classpath: Seq[Path],
  sourcesClasspath: Seq[Path],
  outputFile: File,
  output: Output
) extends ScalaNativeBuild(output) with Link[ScalaNativeBackend.type]:
  private val config: Config =
    val moduleName: String = s"$projectName-${mode.name}"

    val mainClassEffective: Option[String] = mainClass.orElse:
      Option.when(isTest)("scala.scalanative.testinterface.TestMain")

    val nativeConfig: NativeConfig =
      val configured: NativeConfig = NativeConfig.empty
        .withBuildTarget(ScalaNativeLink.toNative(buildTarget))
        .withClang(interceptException(Discover.clang()))
        .withClangPP(interceptException(Discover.clangpp()))
        .withCompileOptions(Discover.compileOptions() ++ compileOptions)
        .withLinkingOptions(Discover.linkingOptions() ++ linkingOptions)
        .withLTO(ScalaNativeLink.toNative(lto))
        .withGC(ScalaNativeLink.toNative(gc))
        .withOptimize(optimize)
        .withMode(ScalaNativeLink.toNative(mode))
        .withMultithreading(multithreading.toOption)
        .withEmbedResources(embedResources)
        .withSanitizer(ScalaNativeLink.toNative(sanitizer))
      // sourcesClassPath unpacks jars only. Project directories go on customSourceRoots.
      // Dependency sources jars are not resolved.
      if sourceLevelDebugging then
        configured.withSourceLevelDebuggingConfig(
          SourceLevelDebuggingConfig.enabled.withCustomSourceRoots(sourcesClasspath)
        )
      else configured

    Config.empty
      .withClassPath(classpath)
      .withSourcesClassPath(Seq.empty)
      .withBaseDir(baseDir)
      .withModuleName(moduleName)
      .withMainClass(mainClassEffective)
      .withTestConfig(isTest)
      .withCompilerConfig(nativeConfig)

  def artifactName: String = config.artifactName
  def artifactPath: Path   = config.artifactPath
  
  override def link(): Unit =
    debug(s"ScalaNativeLink.link($config)")
    interceptException:
      Scope: (scope: Scope) =>
        Build.buildCachedAwait(config
          .withLogger(backendLogger)
        )(using scope)
    // Publish only the linked artifact to outputFile while keeping intermediates in baseDir.
    val target: Path = outputFile.toPath
    Option(target.getParent).foreach(NioFiles.createDirectories(_))
    NioFiles.copy(artifactPath, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.COPY_ATTRIBUTES)

object ScalaNativeLink:
  private def toNative(lto: LTO): LTON = lto match
    case LTO.None => LTON.none
    case LTO.Thin => LTON.thin
    case LTO.Full => LTON.full

  private def toNative(gc: GC): GCN = gc match
    case GC.None   => GCN.none
    case GC.Boehm  => GCN.boehm
    case GC.Immix  => GCN.immix
    case GC.Commix => GCN.commix

  private def toNative(mode: Mode): ModeN = mode match
    case Mode.Debug       => ModeN.debug
    case Mode.ReleaseFast => ModeN.releaseFast
    case Mode.ReleaseFull => ModeN.releaseFull
    case Mode.ReleaseSize => ModeN.releaseSize

  private def toNative(buildTarget: BuildTarget): BuildTargetN = buildTarget match
    case BuildTarget.Application => BuildTargetN.application
    case BuildTarget.LibraryDynamic => BuildTargetN.libraryDynamic
    case BuildTarget.LibraryStatic => BuildTargetN.libraryStatic

  private def toNative(sanitizer: Sanitizer): Option[SanitizerN] = sanitizer match
    case Sanitizer.None => None
    case Sanitizer.Address => Some(SanitizerN.AddressSanitizer)
    case Sanitizer.Thread => Some(SanitizerN.ThreadSanitizer)
    case Sanitizer.Undefined => Some(SanitizerN.UndefinedBehaviourSanitizer)
