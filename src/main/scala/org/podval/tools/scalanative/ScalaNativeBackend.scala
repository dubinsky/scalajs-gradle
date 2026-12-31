package org.podval.tools.scalanative

import org.gradle.api.Project
import org.gradle.api.Action
import org.gradle.api.ActionConfiguration
import org.gradle.api.artifacts.{CacheableRule, ComponentMetadataContext, ComponentMetadataRule, DirectDependenciesMetadata}
import org.gradle.api.plugins.jvm.internal.JvmPluginServices
import org.podval.tools.build.{DependencyRequirement, ScalaDependency, ScalaLibrary, ScalaBinaryVersion, Version}
import org.podval.tools.nonjvm.NonJvmBackend
import javax.inject.Inject

object ScalaNativeBackend extends NonJvmBackend(
  name = "Scala Native",
  group = "org.scala-native",
  versionDefault = Version("0.5.14"),
  sourceRoot = "native",
  artifactSuffix = "native0.5",
  pluginDependenciesConfigurationName = "scalanative",
  areCompilerPluginsBuiltIntoScala3 = false
):
  override def apply(
    project: Project,
    jvmPluginServices: JvmPluginServices,
    isRunningInIntelliJ: Boolean
  ): Unit =
    super.apply(project, jvmPluginServices, isRunningInIntelliJ)
    ScalaNativeLinkTask.configureTasks(project)

  override protected type MainLink     = ScalaNativeLinkTask.Main
  override protected type TestLink     = ScalaNativeLinkTask.Test
  override protected type MainRun      = ScalaNativeRunTask .Main
  override protected type TestTaskType = ScalaNativeRunTask .Test

  override protected def linkTaskClass    : Class[ScalaNativeLinkTask.Main] = classOf[ScalaNativeLinkTask.Main]
  override protected def testLinkTaskClass: Class[ScalaNativeLinkTask.Test] = classOf[ScalaNativeLinkTask.Test]
  override protected def runTaskClass     : Class[ScalaNativeRunTask .Main] = classOf[ScalaNativeRunTask .Main]
  override protected def testTaskClass    : Class[ScalaNativeRunTask .Test] = classOf[ScalaNativeRunTask .Test]

  override protected def compilerPlugin: ScalaDependency =
    scalaDependency(artifact = "nscplugin", what = "Compiler Plugin")
  
  override protected def junit4Plugin: ScalaDependency =
    scalaDependency(artifact = "junit-plugin", what = "JUnit4 Compiler Plugin for generating bootstrappers")
  
  override protected def linker: ScalaDependency =
    scalaDependency(artifact = "tools", what = "Build Tools, including Linker")
  
  override protected def testAdapter: ScalaDependency =
    scalaDependency(artifact = "test-runner", what = "Test Runner")
    
  override protected def testBridge: ScalaDependency =
    scalaDependency(artifact = "test-interface", what = "SBT Test Interface")

  override protected def library(scalaLibrary: ScalaLibrary): ScalaDependency = (
    scalaLibrary.scalaVersion.binaryVersion match
      case _: ScalaBinaryVersion.Scala3 =>
        scalaDependency(artifact = "scala3lib", what = "Scala 3 Library").scala3
      case _ =>
        scalaDependency(artifact = "scalalib" , what = "Scala 2 Library").scala2
  ).versionCompound

  override protected def pluginDependencies: Array[ScalaDependency] = Array.empty
  override protected def withDefaultVersion(project: Project): Array[ScalaDependency] = Array.empty

  override protected def withBackendVersion: Array[ScalaDependency] =
    Array("Native", "C", "Posix", "Windows", "Java", "Aux")
      .map(name => scalaDependency(artifact = s"${name.toLowerCase}lib", what = s"$name Library"))

  override protected def junit4: JUnit4ScalaNative.type = JUnit4ScalaNative

  override protected def scalaCompileParameters(scalaLibrary: ScalaLibrary): Seq[String] =
    scalaLibrary.scalaVersion.binaryVersion match
      // Lets Scala 2.13 read TASTy published by Scala 3.7 and earlier.
      case ScalaBinaryVersion.Scala2_13 => Seq("-Ytasty-reader")
      case _ => Seq.empty
  
  override protected def implementation(scalaLibrary: ScalaLibrary): Array[DependencyRequirement] = Array.empty

  // MUnit 1.3.7 dropped the POM exclusions that kept Scala 2.13 native libraries
  // off a Scala 3 classpath. portable-scala-reflect publishes only a 2.13 native
  // artifact, and that POM still depends on Scala Native 0.5.2 libraries.
  override protected def configureResolution(
    project: Project,
    projectScalaLibrary: ScalaLibrary
  ): Unit =
    val backendSuffix: String = projectScalaLibrary.scalaVersion.crossVersion.toString
    // Scala 3.8 and later use scala3lib. Earlier Scala 3 still uses scalalib for Scala 2.13.
    val scalaLibrarySuffix: String = projectScalaLibrary.scalaVersion.binaryVersion match
      case ScalaBinaryVersion.Scala3WithScala3Library => backendSuffix
      case _ => projectScalaLibrary.scala2BinaryVersionPrefix.toString
    project.getDependencies.getComponents.all(
      classOf[DropMismatchedNativeLibraries],
      new Action[ActionConfiguration]:
        override def execute(configuration: ActionConfiguration): Unit =
          configuration.params(backendSuffix, scalaLibrarySuffix)
    )

  def mismatchedNativeModule(
    module: String,
    backendScalaSuffix: String,
    scalaLibrarySuffix: String
  ): Boolean =
    val marker: String = s"_${artifactSuffix.get}_"
    val index: Int = module.lastIndexOf(marker)
    if index < 0 then false
    else
      val suffix: String = module.substring(index + marker.length)
      suffix != backendScalaSuffix &&
        !(module.startsWith("scalalib_") && suffix == scalaLibrarySuffix)

// Drops Scala Native libraries published for a different Scala binary version
// from every resolved component. portable-scala-reflect's Scala 3 native consumers
// still need that library's 2.13 artifact, but not its 0.5.2 Scala 2.13 native libraries.
// Scala 3 before 3.8 still links scalalib for Scala 2.13.
@CacheableRule
abstract class DropMismatchedNativeLibraries @Inject() (
  backendScalaSuffix: String,
  scalaLibrarySuffix: String
) extends ComponentMetadataRule:
  override def execute(context: ComponentMetadataContext): Unit =
    def drop(dependencies: DirectDependenciesMetadata): Unit =
      dependencies.removeIf: dependency =>
        dependency.getGroup == "org.scala-native" &&
          ScalaNativeBackend.mismatchedNativeModule(
            dependency.getName,
            backendScalaSuffix,
            scalaLibrarySuffix
          )

    context.getDetails.allVariants: variant =>
      variant.withDependencies(new Action[DirectDependenciesMetadata]:
        override def execute(dependencies: DirectDependenciesMetadata): Unit = drop(dependencies)
      )
