package org.podval.tools.scalanative

import org.gradle.api.Project
import org.gradle.api.file.ConfigurableFileCollection
import org.gradle.api.provider.{ListProperty, Property}
import org.gradle.api.tasks.{CacheableTask, Input, InputFiles, Internal, LocalState, Optional, OutputFile, PathSensitive, PathSensitivity}
import org.podval.tools.nonjvm.{LinkTask, Named}
import org.podval.tools.util.{Configurations, Tasks}
import java.io.File
import java.util.Collections
import scala.jdk.CollectionConverters.{ListHasAsScala, SeqHasAsJava, SetHasAsScala}

trait ScalaNativeLinkTask extends LinkTask[ScalaNativeBackend.type]:
  protected def mainClass: Option[String]

  @Input def getMode: Property[String]

  @Input def getLto: Property[String]

  @Input def getGc: Property[String]

  @Input def getOptimize: Property[Boolean]

  @Input def getMultithreading: Property[String]

  @Input def getEmbedResources: Property[Boolean]

  @Input def getBuildTarget: Property[String]

  @Input def getSanitizer: Property[String]

  @Input def getSourceLevelDebugging: Property[Boolean]

  // Filled only when source-level debugging is on, so a debug-off link does not
  // take the source directories as a cache input.
  @InputFiles
  @PathSensitive(PathSensitivity.RELATIVE)
  def getSourceDirectories: ConfigurableFileCollection

  @Input def getCompileOptions: ListProperty[String]
  getCompileOptions.convention(List.empty.asJava)

  @Input def getLinkingOptions: ListProperty[String]
  getLinkingOptions.convention(List.empty.asJava)

  @Input def getProjectName: Property[String]

  // Used only to name the binary. ProviderFactory.systemProperty keeps it a configuration-cache input.
  @Input def getTargetOsName: Property[String]

  // Clang intermediates (.ll, .o) live here so they stay out of the Gradle build cache
  // and out of ScalaNativeRunTask's input fingerprinting.
  @LocalState final def getWorkDirectory: File = outputFile("work")

  // Clean output directory containing only the final linked artifact (no overlapping @OutputDirectory).
  @Internal final def getNativeDirectory: File = outputFile("out")

  // Scala Native's artifact path, without loading the native toolchain.
  // getOutputFile is called while Gradle checks outputs, before the task action installs that toolchain.
  @OutputFile final def getOutputFile: File =
    val osName: String = getTargetOsName.get
    File(
      getNativeDirectory,
      ScalaNativeLinkTask.outputFileName(
        projectName = getProjectName.get,
        modeName = Mode(getMode).name,
        buildTarget = BuildTarget(getBuildTarget),
        isTest = isTest,
        osName = osName
      )
    )

  override lazy val link: ScalaNativeLink = ScalaNativeLink(
    lto = LTO(getLto),
    gc = GC(getGc),
    optimize = Optimize(getOptimize),
    mode = Mode(getMode),
    multithreading = Multithreading(getMultithreading),
    embedResources = EmbedResources(getEmbedResources),
    buildTarget = BuildTarget(getBuildTarget),
    sanitizer = Sanitizer(getSanitizer),
    sourceLevelDebugging = SourceLevelDebugging(getSourceLevelDebugging),
    compileOptions = getCompileOptions.get.asScala.toList,
    linkingOptions = getLinkingOptions.get.asScala.toList,
    baseDir = getWorkDirectory.toPath,
    projectName = getProjectName.get,
    mainClass = mainClass,
    isTest = isTest,
    classpath = runtimeClasspath.map(_.toPath),
    sourcesClasspath = getSourceDirectories.getFiles.asScala.toSeq.map(_.toPath),
    outputFile = getOutputFile,
    output = output
  )

object ScalaNativeLinkTask:
  // Matches Config.artifactName in Scala Native 0.5.13. baseName is the module name.
  def outputFileName(
    projectName: String,
    modeName: String,
    buildTarget: BuildTarget,
    isTest: Boolean,
    osName: String
  ): String =
    val windows: Boolean = osName.startsWith("Win")
    val mac: Boolean = osName.startsWith("Mac")
    val moduleName: String = s"$projectName-$modeName"
    val testSuffix: String = if isTest then "-test" else ""
    buildTarget match
      case BuildTarget.Application =>
        val extension: String = if windows then ".exe" else ""
        s"$moduleName$testSuffix$extension"
      case BuildTarget.LibraryDynamic =>
        val prefix: String = if windows then "" else "lib"
        val extension: String = if windows then ".dll" else if mac then ".dylib" else ".so"
        s"$prefix$moduleName$testSuffix$extension"
      case BuildTarget.LibraryStatic =>
        val prefix: String = if windows then "" else "lib"
        val extension: String = if windows then ".lib" else ".a"
        s"$prefix$moduleName$testSuffix$extension"

  def configureTasks(project: Project): Unit =
    val projectName: String = project.getName
    val providers = project.getProviders
    Tasks.configureEach(
      project,
      classOf[ScalaNativeLinkTask],
      (task: ScalaNativeLinkTask) =>
        Mode.convention(task.getMode, providers)
        LTO.convention(task.getLto, providers)
        GC.convention(task.getGc, providers)
        Optimize.convention(task.getOptimize, providers)
        Multithreading.convention(task.getMultithreading, providers)
        EmbedResources.convention(task.getEmbedResources, providers)
        Sanitizer.convention(task.getSanitizer, providers)
        SourceLevelDebugging.convention(task.getSourceLevelDebugging, providers)
        Named.listConvention(
          task.getCompileOptions,
          providers,
          gradlePropertyName = "org.podval.tools.scalanative.compileOptions",
          envKey = None
        )
        Named.listConvention(
          task.getLinkingOptions,
          providers,
          gradlePropertyName = "org.podval.tools.scalanative.linkingOptions",
          envKey = None
        )
        task.getTargetOsName.set(providers.systemProperty("os.name").orElse(""))
        task.getProjectName.set(projectName)
    )
    // The build script sets mainClass after the plugin's configureEach action, including from
    // afterEvaluate. Read it in the next NotifyAfterEvaluate batch. convention stores a plain
    // value, and a Gradle property still wins.
    // Version-specific roots on this project are added by an earlier afterEvaluate.
    // Shared directories copied after that are filled in by refreshSourceDirectories.
    project.afterEvaluate((_: Project) =>
      project.afterEvaluate((_: Project) =>
        val evaluatedProviders = project.getProviders
        Tasks.configureEach(
          project,
          classOf[ScalaNativeLinkTask],
          (task: ScalaNativeLinkTask) =>
            BuildTarget.convention(
              task.getBuildTarget,
              evaluatedProviders,
              evaluatedProviders.provider(() => inferredBuildTargetName(task))
            )
        )
        refreshSourceDirectories(project)
      )
    )

  // Shared sources can be attached after this project's afterEvaluate, when that
  // shared project is evaluated later. Replace the list so source-level debugging
  // sees those directories.
  def refreshSourceDirectories(project: Project): Unit =
    Tasks.configureEach(
      project,
      classOf[ScalaNativeLinkTask],
      (task: ScalaNativeLinkTask) =>
        val sourceSet = Configurations.sourceSet(project, task.isTest)
        val resources = sourceSet.getResources.getSrcDirs.asScala.toSet
        val languageDirs: java.util.List[File] =
          (sourceSet.getAllSource.getSrcDirs.asScala.toSet -- resources).toList.asJava
        val enabled: Boolean = task.getSourceLevelDebugging.get()
        task.getSourceDirectories.setFrom(if enabled then languageDirs else Collections.emptyList[File]())
    )

  private def inferredBuildTargetName(task: ScalaNativeLinkTask): String = task match
    case main: Main =>
      if presentMainClass(main.getMainClass).isDefined then BuildTarget.Application.name
      else BuildTarget.LibraryDynamic.name
    case _ =>
      BuildTarget.Application.name

  // An empty string is absent, matching Named: it falls through to library-dynamic.
  private def presentMainClass(property: Property[String]): Option[String] =
    Option(property.getOrNull).filter(_.nonEmpty)

  @CacheableTask
  abstract class Main extends LinkTask.Main[ScalaNativeBackend.type] with ScalaNativeLinkTask:
    @Input @Optional def getMainClass: Property[String]
    override protected def mainClass: Option[String] = ScalaNativeLinkTask.presentMainClass(getMainClass)

  @CacheableTask
  abstract class Test extends LinkTask.Test[ScalaNativeBackend.type] with ScalaNativeLinkTask:
    override protected def mainClass: Option[String] = None
