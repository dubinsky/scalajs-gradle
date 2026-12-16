package org.podval.tools.scalanative

import org.podval.tools.build.Output
import org.podval.tools.nonjvm.Link
import org.podval.tools.util.Files
import scala.scalanative.build.{Build, BuildTarget, Config, Discover, NativeConfig, GC as GCN, LTO as LTON, Mode as ModeN}
import scala.scalanative.util.Scope
import java.io.File
import java.nio.file.Path

final class ScalaNativeLink(
  lto: LTO,
  gc: GC,
  optimize: Boolean,
  mode: Mode,
  multithreading: Multithreading,
  embedResources: Boolean,
  compileOptions: Seq[String],
  linkingOptions: Seq[String],
  baseDir: Path,
  projectName: String,
  mainClass: Option[String],
  isTest: Boolean,
  classpath: Seq[Path],
  sourcesClasspath: Seq[Path],
  binaryPathFile: File,
  output: Output
) extends ScalaNativeBuild(output) with Link[ScalaNativeBackend.type]:
  private val config: Config =
    val moduleName: String = s"$projectName-${mode.name}"

    val mainClassEffective: Option[String] = mainClass.orElse:
      Option.when(isTest)("scala.scalanative.testinterface.TestMain")

    val buildTarget: BuildTarget = mainClassEffective match
      case Some(_) => BuildTarget.application
      case None => BuildTarget.libraryDynamic

    val nativeConfig: NativeConfig = NativeConfig.empty
      .withBuildTarget(buildTarget)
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

    Config.empty
      .withClassPath(classpath)
      .withSourcesClassPath(sourcesClasspath)
      .withBaseDir(baseDir)
      .withModuleName(moduleName)
      .withMainClass(mainClassEffective)
      .withTestConfig(isTest)
      .withCompilerConfig(nativeConfig)

  def artifactName: String = config.artifactName
  def artifactPath: Path   = config.artifactPath
  
  override def link(): Unit =
    debug(s"ScalaNativeLink.link($config)")
    interceptException(
      Build.buildCachedAwait(config
        .withLogger(backendLogger)
      )(using Scope.forever)
    )
    // File name only. A build-cache hit restores this file next to the binary in the
    // local build directory; an absolute path would still name the machine that linked.
    Files.write(binaryPathFile, artifactPath.getFileName.toString)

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
