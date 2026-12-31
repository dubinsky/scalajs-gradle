package org.podval.tools.build

import org.gradle.api.GradleException
import org.podval.tools.test.framework
import org.podval.tools.util.Scala212Collections.arrayFind
import sbt.testing.{Fingerprint, Runner, Framework as FrameworkSBT}

// Based on sbt.TestFramework.
abstract class TestFramework(
  val name: String,
  val nameSbt: String, // Name as reported by the framework
  val className: String,
  val sharedPackages: Array[String],
  val tagOptions: Option[TagOptions],
  val usesTestSelectorAsNested: Boolean,
  val additionalOptions: Array[String]
) derives CanEqual:
  final override def toString: String = name

  def isBackendSupported(backend: Backend): Boolean = true

  // Note: `isScala3` parameter is needed only to accommodate AirSpec,
  // so if the need goes away, this can be simplified ;)
  def isBackendSupported(backend: Backend, isScala3: Boolean): Boolean = isBackendSupported(backend)
  
  // Specs2 publishes different artifacts for Scala 2, for Scala 3 before 3.9, and from 3.9 on.
  def versionDefault(scalaVersion: ScalaVersion): Option[Version] = None

  // Note: `isJvm` parameter is needed only to accommodate MUnit,
  // which as of v1.2.4 throws an exception if a JVM-specific parameter is supplied on Scala.js or Scala Native.
  def additionalOptions(isJvm: Boolean): Array[String] = additionalOptions

  def additionalOptions(isJvm: Boolean, reportsDirectory: String): Array[String] =
    additionalOptions(isJvm)

  def dependency: JvmDependency

  final def withVersion(
    backend: Backend,
    scalaLibrary: ScalaLibrary,
    version: Option[Version]
  ): DependencyVersion =
    val dependencyForBackend: JvmDependency = dependency.forBackend(Some(backend))
    dependencyForBackend
      .withVersion(
        scalaLibrary,
        version
          .orElse(versionDefault(scalaLibrary.scalaVersion))
          .getOrElse(dependencyForBackend.versionDefault)
      )

  final def loaded(frameworkSBT: FrameworkSBT) = TestFramework.Loaded(this, frameworkSBT)

  final def load: TestFramework.Loaded = tryLoad.getOrElse(throw GradleException(s"Failed to load test framework $this!"))

  final def tryLoad: Option[TestFramework.Loaded] =
    try Class
      .forName(className)
      .getDeclaredConstructor()
      .newInstance()
    match
      case frameworkSBT: FrameworkSBT => Some(loaded(frameworkSBT))
      case other => throw GradleException(s"${other.getClass.getName} is not an SBT framework!")
    catch
      case _: ClassNotFoundException => None

object TestFramework:
  final class Loaded(
    val framework: TestFramework,
    frameworkSBT: FrameworkSBT
  ):
    require(framework.nameSbt == nameSbt)

    def nameSbt: String = frameworkSBT.name

    def fingerprints: Array[Fingerprint] = frameworkSBT.fingerprints

    def runner(args: Array[String]): Runner = frameworkSBT.runner(
      args,
      Array.empty,
      frameworkSBT.getClass.getClassLoader
    )
  
  // Resolve one framework without initializing the others.
  // TestClassRun.read runs in the worker, and each framework object can pull in backend classes.
  def forNameSbt(nameSbt: String): TestFramework = nameSbt match
    case "JUnit" => org.podval.tools.jvm.JUnit4Jvm
    case "Scala.js JUnit test framework" => org.podval.tools.scalajs.JUnit4ScalaJS
    case "Scala Native JUnit test framework" => org.podval.tools.scalanative.JUnit4ScalaNative
    case "airspec" => framework.AirSpec
    case "Hedgehog" => framework.Hedgehog
    case "munit" => framework.MUnit
    case "ScalaCheck" => framework.ScalaCheck
    case "Scalaprops" => framework.Scalaprops
    case "ScalaTest" => framework.ScalaTest
    case "specs2" => framework.Specs2
    case "utest" => framework.UTest
    case "weaver-cats-effect" => framework.WeaverTest
    case zio if zio.contains("ZIO Test") => framework.ZioTest
    case _ => throw GradleException(s"Test framework for '$nameSbt' not found")

  def find(p: TestFramework => Boolean, what: String): TestFramework =
    arrayFind(all, p).getOrElse(throw GradleException(s"Test framework for '$what' not found"))

  lazy val all: Array[TestFramework] = Array(
    org.podval.tools.jvm.JUnit4Jvm,
    org.podval.tools.scalajs.JUnit4ScalaJS,
    org.podval.tools.scalanative.JUnit4ScalaNative,
    framework.AirSpec,
    framework.Hedgehog,
    framework.MUnit,
    framework.ScalaCheck,
    framework.Scalaprops,
    framework.ScalaTest,
    framework.Specs2,
    framework.UTest,
    framework.WeaverTest,
    framework.ZioTest
  )
