package org.podval.tools.backend

import groovy.lang.{Closure, DelegatesTo}
import org.gradle.api.{Project, Transformer}
import org.gradle.api.provider.Property
import org.podval.tools.build.{Artifact, Backend, DependencyVersion, ScalaDependency, ScalaLibrary,
  TestFramework, Version}
import org.podval.tools.jvm.{JUnit4Jvm, JvmBackend}
import org.podval.tools.nonjvm.NonJvmBackend
import org.podval.tools.scalajs.{JUnit4ScalaJS, ScalaJSBackend}
import org.podval.tools.scalanative.{JUnit4ScalaNative, ScalaNativeBackend}
import org.podval.tools.util.Extensions
import javax.inject.Inject

// Note: Gradle extensions must be abstract.
abstract class BackendExtension @Inject(
  project: Project,
  val getBackend: Backend,
  val isRunningInIntelliJ: Boolean
) extends WithProject(project):
  final def getName      : String = getBackend.name
  final def getSourceRoot: String = getBackend.sourceRoot
  final def getSuffix    : String = Artifact.suffix(getBackend, getScalaLibrary)

  def getUseArtifactSuffix: Property[Boolean]
  // Linked here, read from the jar listener after this project's build script
  // and its afterEvaluate. The mixed parent was configured first.
  // An explicit value wins over the inherited convention.
  UseArtifactSuffix.prepare(project, getUseArtifactSuffix)

  // Controls whether Scala.js projects automatically add org.scala-js:scalajs-dom to implementation.
  def getIncludeDom: Property[Boolean]
  getIncludeDom.convention(true)

  private def nonJvmBackend: NonJvmBackend = getBackend match
    case nonJvm: NonJvmBackend => nonJvm
    case backend => error(s"backend must be a non-JVM backend, not ${backend.name}")

  final def getBackendVersion: String = nonJvmBackend.backendVersion(project, getScalaLibrary).toString
  final def getNonJvmJUnit4present: Boolean = nonJvmBackend.junit4present(project)
  
  final def isScala3: Boolean = getScalaLibrary.scalaVersion.binaryVersion.isScala3

  // Groovy exposes these as jvm, js, and native. Kotlin keeps the is prefix.
  final def isJvm: Boolean = getBackend eq JvmBackend
  final def isJs: Boolean = getBackend eq ScalaJSBackend
  final def isNative: Boolean = getBackend eq ScalaNativeBackend

  final def getScalaVersion: String = getScalaLibrary.scalaVersion.toString
  final def getScalaBinaryVersion: Version = getScalaLibrary.scalaBinaryVersionPrefix
  final def getScala2BinaryVersion: Version = getScalaLibrary.scala2BinaryVersionPrefix

  private var scalaLibrary: Option[ScalaLibrary] = None

  final def getScalaLibrary: ScalaLibrary =
    scalaLibrary.getOrElse:
      val detected: ScalaLibrary = detectScalaLibrary()
      scalaLibrary = Some(detected)
      detected

  // testFramework and scalaDependency can read the library while dependencies {} is still running.
  // A later scala-library declaration is visible only after the build script finishes.
  final def recheckScalaLibrary(): Unit =
    val detected: ScalaLibrary = detectScalaLibrary()
    scalaLibrary match
      case None => scalaLibrary = Some(detected)
      case Some(previous) => require(
        detected == previous,
        s"Scala library changed from $previous to $detected"
      )

  private def detectScalaLibrary(): ScalaLibrary =
    val result: ScalaLibrary = ScalaLibrary.fromImplementationConfiguration(project)
    require(
      result.scalaVersion == getScalaVersionFromScalaExtension,
      s"Scala library $result does not match scala.scalaVersion ${getScalaVersionFromScalaExtension}"
    )
    result

  final def getPluginScalaBinaryVersion: Version = getPluginScalaLibrary.scalaBinaryVersionPrefix
  final def getPluginScala2BinaryVersion: Version = getPluginScalaLibrary.scala2BinaryVersionPrefix
  final lazy val getPluginScalaLibrary: ScalaLibrary = ScalaLibrary.fromAmbientClasspath(project)

  final def junit4(): String = junit4(None)

  final def junit4(version: String): String = junit4(Some(Version(version)))

  private def junit4(version: Option[Version]): String =
    val framework: TestFramework = getBackend match
      case JvmBackend => JUnit4Jvm
      case ScalaJSBackend => JUnit4ScalaJS
      case ScalaNativeBackend => JUnit4ScalaNative
    framework
      .withVersion(
        backend = getBackend,
        scalaLibrary = getScalaLibrary,
        version = version
      )
      .dependencyNotation

  final def testFramework(frameworkClass: Class[? <: TestFramework]): String =
    testFramework(frameworkClass, None)

  final def testFramework(frameworkClass: Class[? <: TestFramework], version: String): String =
    testFramework(frameworkClass, Some(Version(version)))

  private def testFramework(
    frameworkClass: Class[? <: TestFramework],
    version: Option[Version]
  ): String =
    val expectedName: String = frameworkClass.getName
    TestFramework
      .find(
        framework =>
          val actualName: String = framework.getClass.getName
          actualName == expectedName || actualName == s"$expectedName$$",
        frameworkClass.toString
      )
      .withVersion(
        backend = getBackend,
        scalaLibrary = getScalaLibrary,
        version = version
      )
      .dependencyNotation

  final def scalaDependency(group: String, artifact: String, version: String): String =
    scalaDependency(group, artifact, version, BackendExtension.idConfigure)

  final def scalaDependency(
    group: String,
    artifact: String,
    version: String,
    @DelegatesTo(classOf[ScalaDependency]) configure: BackendExtension.Configure
  ): String =
    withVersion(group, artifact, version, identity, closureResult(configure), getScalaLibrary).dependencyNotation

  // The callback returns the dependency it wants versioned.
  // Transformer keeps that value. Action would discard it.
  final def scalaDependency(
    group: String,
    artifact: String,
    version: String,
    configure: Transformer[ScalaDependency, ScalaDependency]
  ): String =
    withVersion(group, artifact, version, identity, configure.transform, getScalaLibrary).dependencyNotation

  final def pluginDependency(group: String, artifact: String, version: String): String =
    pluginDependency(group, artifact, version, BackendExtension.idConfigure)

  final def pluginDependency(
    group: String,
    artifact: String,
    version: String,
    @DelegatesTo(classOf[ScalaDependency]) configure: BackendExtension.Configure
  ): String =
    withVersion(group, artifact, version, _.jvm, closureResult(configure), getPluginScalaLibrary).dependencyNotation

  final def pluginDependency(
    group: String,
    artifact: String,
    version: String,
    configure: Transformer[ScalaDependency, ScalaDependency]
  ): String =
    withVersion(group, artifact, version, _.jvm, configure.transform, getPluginScalaLibrary).dependencyNotation

  private def closureResult(configure: BackendExtension.Configure): ScalaDependency => ScalaDependency =
    (dependency: ScalaDependency) => configure.call(dependency)

  private def withVersion(
    group: String,
    artifact: String,
    version: String,
    transform: ScalaDependency => ScalaDependency,
    configure: ScalaDependency => ScalaDependency,
    scalaLibrary: ScalaLibrary
  ): DependencyVersion = configure(
    transform(
      ScalaDependency(
        backend = getBackend,
        name = s"$group:$artifact:$version",
        group = group,
        versionDefault = Version(version),
        artifact = artifact
      )
    )
  )
    .withVersion(
      scalaLibrary = scalaLibrary,
      version = Version(version)
    )

object BackendExtension:
  private type Configure = Closure[ScalaDependency]
  
  private def idConfigure: Configure = Closure.IDENTITY.asInstanceOf[Configure]

  val extensionName: String = "scalaBackend"

  def get(project: Project): BackendExtension = Extensions.getByName(project, extensionName)

  def create(
    project: Project,
    backend: Backend,
    isRunningInIntelliJ: Boolean
  ): BackendExtension = Extensions.create(
    project,
    extensionName,
    classOf[BackendExtension],
    backend,
    isRunningInIntelliJ
  )
