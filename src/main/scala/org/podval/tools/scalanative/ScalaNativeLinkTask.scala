package org.podval.tools.scalanative

import org.gradle.api.Project
import org.gradle.api.file.{ConfigurableFileCollection, Directory, RegularFile, RegularFileProperty}
import org.gradle.api.provider.{ListProperty, Property, Provider}
import org.gradle.api.tasks.{CacheableTask, Input, InputFiles, Internal, LocalState, Optional, OutputFile, PathSensitive, PathSensitivity, SourceSet}
import org.podval.tools.backend.{BackendExtension, BackendLayout, IntelliJIdea, IntelliJSharedSources, SingleBackendProject}
import org.podval.tools.nonjvm.{LinkTask, TaskOption}
import org.podval.tools.util.{Configurations, Extensions, Files, Projects, Strings, Tasks}
import java.io.File
import java.util.Collections
import java.util.function.BiFunction
import scala.jdk.CollectionConverters.{MapHasAsScala, SeqHasAsJava, SetHasAsScala}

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

  // Clang intermediates (.ll, .o) live here so they stay out of the Gradle build cache
  // and out of ScalaNativeRunTask's input fingerprinting.
  @LocalState final def getWorkDirectory: File = outputFile("work")

  // Clean output directory containing only the final linked artifact (no overlapping @OutputDirectory).
  @Internal final def getNativeDirectory: File = outputFile("out")

  // Scala Native's artifact path, without loading the native toolchain.
  // Wired lazily as a RegularFileProperty so downstream tasks inherit the link dependency via flatMap.
  @OutputFile def getOutputFile: RegularFileProperty

  @Input def getClangPath: Property[String]
  @Input def getClangVersion: Property[String]
  @Input def getClangTriple: Property[String]
  @Input def getClangppPath: Property[String]
  @Input def getClangppVersion: Property[String]

  override def link: ScalaNativeLink = ScalaNativeLink(
    lto = LTO(getLto),
    gc = GC(getGc),
    optimize = ScalaNativeOptions.optimize(getOptimize),
    mode = Mode(getMode),
    multithreading = Multithreading(getMultithreading),
    embedResources = ScalaNativeOptions.embedResources(getEmbedResources),
    buildTarget = BuildTarget(getBuildTarget),
    sanitizer = Sanitizer(getSanitizer),
    sourceLevelDebugging = ScalaNativeOptions.sourceLevelDebugging(getSourceLevelDebugging),
    compileOptions = ScalaNativeOptions.compileOptions(getCompileOptions),
    linkingOptions = ScalaNativeOptions.linkingOptions(getLinkingOptions),
    baseDir = getWorkDirectory.toPath,
    projectName = getProjectName.get,
    mainClass = mainClass,
    isTest = isTest,
    classpath = runtimeClasspath.map(_.toPath),
    sourcesClasspath = getSourceDirectories.getFiles.asScala.toSeq.map(_.toPath),
    outputFile = getOutputFile.get.getAsFile,
    output = output
  )

object ScalaNativeLinkTask:
  // Named BiFunctions so Gradle's configuration cache can reload lazy outputFile providers on reuse.
  private object StringPairBiFunction extends BiFunction[String, String, (String, String)]:
    override def apply(first: String, second: String): (String, String) = (first, second)

  private object StringTripleBiFunction extends BiFunction[(String, String), String, (String, String, String)]:
    override def apply(pair: (String, String), third: String): (String, String, String) = (pair._1, pair._2, third)

  private final class OutputFileNameBiFunction(isTest: Boolean)
    extends BiFunction[(String, String, String), String, String]:
    override def apply(triple: (String, String, String), clangTriple: String): String =
      outputFileName(
        projectName = triple._1,
        modeName = Mode.parse(triple._2).name,
        buildTarget = BuildTarget.parse(triple._3),
        isTest = isTest,
        triple = clangTriple
      )

  private object DirFileBiFunction extends BiFunction[Directory, String, RegularFile]:
    override def apply(dir: Directory, name: String): RegularFile = dir.file(name)

  // Matches Config.artifactName in Scala Native 0.5.14. baseName is the module name.
  // A realized link task always records a clang triple, so Scala Native's host-OS fallback never applies.
  // The triple is the one recorded from the task compileOptions. SCALANATIVE_COMPILE_OPTIONS is not an input.
  def outputFileName(
    projectName: String,
    modeName: String,
    buildTarget: BuildTarget,
    isTest: Boolean,
    triple: String
  ): String =
    val windows: Boolean = triple.contains("win32") || triple.contains("windows")
    val mac: Boolean = targetsMac(triple)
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

  // Scala Native 0.5.14 Config.targetsWindows and Config.targetsApple use these substring checks.
  // Config.targetsMac is an Apple triple whose appleSdkName is empty.
  private def targetsMac(triple: String): Boolean =
    val apple: Boolean = triple.contains("mac") || triple.contains("apple") || triple.contains("darwin")
    apple && !nonMacAppleSdk(triple)

  private def nonMacAppleSdk(triple: String): Boolean =
    val (os: String, env: String) = parseOsEnv(triple)
    os match
      case "ios" if env == "macabi" => false
      case "ios" | "tvos" | "watchos" | "xros" => true
      case _ => false

  // Same component order as Scala Native 0.5.14 TargetTriple.parse. visionos parses as xros.
  private def parseOsEnv(triple: String): (String, String) =
    val components: List[String] = triple.split("-", 4).toList
    def parsed(indexes: Seq[Int], parse: String => String): String =
      indexes.iterator.flatMap(components.lift).map(parse).find(_ != "unknown").getOrElse("unknown")
    (parsed(Seq(2, 1), parseOs), parsed(Seq(3, 2), parseEnv))

  private def parseOs(value: String): String =
    if value.startsWith("ios") then "ios"
    else if value.startsWith("tvos") then "tvos"
    else if value.startsWith("watchos") then "watchos"
    else if value.startsWith("xros") || value.startsWith("visionos") then "xros"
    else if value.startsWith("macos") then "macosx"
    else if value.startsWith("darwin") then "darwin"
    else "unknown"

  private def parseEnv(value: String): String =
    if value.startsWith("macabi") then "macabi"
    else if value.startsWith("simulator") then "simulator"
    else "unknown"

  def configureTasks(project: Project): Unit =
    val projectName: String = project.getName
    val providers = project.getProviders
    Tasks.configureEach(
      project,
      classOf[ScalaNativeLinkTask],
      (task: ScalaNativeLinkTask) =>
        val isTest: Boolean = task.isTest
        Mode.convention(task.getMode, providers)
        LTO.convention(task.getLto, providers)
        GC.convention(task.getGc, providers)
        ScalaNativeOptions.optimize.convention(task.getOptimize, providers)
        Multithreading.convention(task.getMultithreading, providers)
        ScalaNativeOptions.embedResources.convention(task.getEmbedResources, providers)
        Sanitizer.convention(task.getSanitizer, providers)
        ScalaNativeOptions.sourceLevelDebugging.convention(task.getSourceLevelDebugging, providers)
        ScalaNativeOptions.compileOptions.convention(task.getCompileOptions, providers)
        ScalaNativeOptions.linkingOptions.convention(task.getLinkingOptions, providers)
        task.getProjectName.set(projectName)
        val toolchain: Provider[ScalaNativeToolchain] = providers.of(
          classOf[ScalaNativeToolchain.Source],
          spec => spec.parameters(_.getCompileOptions.set(task.getCompileOptions))
        )
        task.getClangPath.set(toolchain.map(_.clangPath))
        task.getClangVersion.set(toolchain.map(_.clangVersion))
        task.getClangTriple.set(toolchain.map(_.clangTriple))
        task.getClangppPath.set(toolchain.map(_.clangppPath))
        task.getClangppVersion.set(toolchain.map(_.clangppVersion))

        // Derived lazily from mainClass so setting mainClass in the build script or afterEvaluate
        // selects 'application' unless buildTarget is overridden.
        // An empty string is absent, matching TaskOption: it falls through to library-dynamic.
        task match
          case main: Main =>
            val inferredBuildTarget: Provider[String] = main.getMainClass
              .map(TaskOption.NonEmptyChoiceTransformer(BuildTarget.Application.name, BuildTarget.LibraryDynamic.name))
              .orElse(BuildTarget.LibraryDynamic.name)
            BuildTarget.convention(task.getBuildTarget, providers, inferredBuildTarget)
          case _ =>
            BuildTarget.convention(task.getBuildTarget, providers)

        val outDir: Provider[Directory] = project.getLayout.getBuildDirectory.dir(s"tmp/${task.getName}/out")
        val fileName: Provider[String] =
          task.getProjectName
            .zip(task.getMode, StringPairBiFunction)
            .zip(task.getBuildTarget, StringTripleBiFunction)
            .zip(task.getClangTriple, OutputFileNameBiFunction(isTest))
        task.getOutputFile.convention(outDir.zip(fileName, DirFileBiFunction))
    )

    // Obtain the toolchain after the build script has set compileOptions, and only for realized
    // link tasks. help leaves those tasks unrealized, so it does not run clang.
    project.afterEvaluate(_ =>
      project.getTasks.withType(classOf[ScalaNativeLinkTask]).configureEach: (task: ScalaNativeLinkTask) =>
        task.getClangTriple.get()
    )

    // Populate sourceDirectories once all projects (including shared source projects) have evaluated,
    // using lazy configureEach so non-realized tasks (e.g., on `./gradlew help`) stay untouched
    // and the stored file collection contains only plain Files for configuration-cache compatibility.
    project.getGradle.projectsEvaluated(_ =>
      Tasks.configureEach(
        project,
        classOf[ScalaNativeLinkTask],
        (task: ScalaNativeLinkTask) =>
          val languageDirs: java.util.List[File] = ScalaNativeLinkTask.languageDirectories(project, task.isTest).asJava
          val enabled: Boolean = task.getSourceLevelDebugging.get()
          task.getSourceDirectories.setFrom(if enabled then languageDirs else Collections.emptyList[File]())
      )
    )

  // link uses main. linkTest uses main and then test, including shared directories that
  // IntelliJ mode leaves off the backend source set. Sorted so Set and readdir order do not matter.
  private[scalanative] def languageDirectories(project: Project, isTest: Boolean): Seq[File] =
    val own: Seq[File] =
      languageDirectories(Configurations.mainSourceSet(project)) ++
      (if isTest then languageDirectories(Configurations.testSourceSet(project)) else Seq.empty)
    val shared: Seq[File] =
      if !IntelliJIdea.runningIn(project.getProviders) then Seq.empty
      else sharedLanguageDirectories(project, isTest)
    (own ++ shared).distinct.sortBy(_.getAbsolutePath)

  private def languageDirectories(sourceSet: SourceSet): Seq[File] =
    val resources: Set[File] = sourceSet.getResources.getSrcDirs.asScala.toSet
    sourceSet.getAllSource.getSrcDirs.asScala.toSeq.filterNot(resources.contains)

  private def sharedLanguageDirectories(project: Project, isTest: Boolean): Seq[File] =
    val extension = BackendExtension.get(project)
    val version = extension.getScalaLibrary.scalaVersion.version
    val versionSuffixes: Seq[String] = 1.to(version.length).map(version.take).map(_.toString)
    sharedProjects(project, extension.getBackend).flatMap: shared =>
      val sourceSets =
        Seq(Configurations.mainSourceSet(shared)) ++
        (if isTest then Seq(Configurations.testSourceSet(shared)) else Seq.empty)
      sourceSets.flatMap: sourceSet =>
        val scalaDirs = IntelliJSharedSources.directories(
          Extensions.getByType(sourceSet, classOf[org.gradle.api.tasks.ScalaSourceDirectorySet])
        )
        matchingScalaDirectories(scalaDirs, versionSuffixes) ++ sourceSet.getJava.getSrcDirs.asScala.toSeq
      .distinct

  private def matchingScalaDirectories(
    directories: Seq[File],
    versionSuffixes: Seq[String]
  ): Seq[File] =
    val plain: Seq[File] = directories.filterNot(SingleBackendProject.isVersionSpecific)
    val matching: Seq[File] = directories
      .flatMap(directory => Option(directory.getParentFile))
      .distinct
      .flatMap(Files.listDirectories)
      .filter: file =>
        Strings.detectPrefix(file.getName, "scala-").exists(versionSuffixes.contains)
    (plain ++ matching).distinct

  private def sharedProjects(project: Project, backend: org.podval.tools.build.Backend): Seq[Project] =
    Option(project.getParent).toSeq.flatMap: parent =>
      val named = parent.getChildProjects.asScala.values.toSeq.filter: sibling =>
        BackendLayout.sharedBackends(Projects.projectDirName(sibling)).exists(_.contains(backend))
      val parentShare = Option.when(File(parent.getProjectDir, "src").exists)(parent).toSeq
      (named ++ parentShare).distinct

  // An empty string is absent, matching TaskOption: it falls through to library-dynamic.
  private def presentMainClass(property: Property[String]): Option[String] =
    Option(property.getOrNull).filter(_.nonEmpty)

  @CacheableTask
  abstract class Main extends LinkTask.Main[ScalaNativeBackend.type] with ScalaNativeLinkTask:
    @Input @Optional def getMainClass: Property[String]
    override protected def mainClass: Option[String] = ScalaNativeLinkTask.presentMainClass(getMainClass)

  @CacheableTask
  abstract class Test extends LinkTask.Test[ScalaNativeBackend.type] with ScalaNativeLinkTask:
    override protected def mainClass: Option[String] = None
