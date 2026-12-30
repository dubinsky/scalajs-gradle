package org.podval.tools.test.detect

import org.gradle.api.internal.file.RelativeFile
import org.gradle.api.internal.tasks.testing.{ClassTestDefinition, TestDefinition, TestDefinitionProcessor}
import org.gradle.api.internal.tasks.testing.detection.TestFrameworkDetector
import org.gradle.internal.Factory
import org.podval.tools.build.{Output, TestEnvironment, TestFramework}
import org.podval.tools.nonjvm.NonJvmJUnit4TestFramework
import org.podval.tools.scalajs.JUnit4ScalaJS
import org.podval.tools.scalanative.JUnit4ScalaNative
import org.podval.tools.test.filter.{TestFilter, TestFilterMatch}
import org.podval.tools.test.run.TestClassRun
import sbt.testing.{AnnotatedFingerprint, Fingerprint, SubclassFingerprint}
import scala.jdk.CollectionConverters.ListHasAsScala
import java.io.File

// Inspired by org.gradle.api.internal.tasks.testing.detection.AbstractTestFrameworkDetector.
final class SbtTestFrameworkDetector(
  val output: Output,
  testEnvironment: TestEnvironment[?],
  testFilter: TestFilter,
  testTaskTemporaryDir: Factory[File]
) extends TestFrameworkDetector:
  
  private var testClassesDirectories: Option[List[File]] = None
  override def setTestClasses(value: java.util.List[File]): Unit = testClassesDirectories = Some(value.asScala.toList)

  private var testClasspath: Option[List[File]] = None
  override def setTestClasspath(value: java.util.List[File]): Unit = testClasspath = Some(value.asScala.toList)

  private var testDefinitionProcessor: Option[TestDefinitionProcessor[TestDefinition]] = None

  override def startDetection(value: TestDefinitionProcessor[? >: ClassTestDefinition]): Unit =
    testDefinitionProcessor = Some(value.asInstanceOf[TestDefinitionProcessor[TestDefinition]])

  private lazy val detectors: Seq[FingerprintDetector] =
    for
      framework: TestFramework.Loaded <- testEnvironment.loadFrameworks(testClasspath.get)
      fingerprint: Fingerprint <- framework.fingerprints
    yield fingerprint match
      case subclassFingerprint : SubclassFingerprint  => SubclassFingerprintDetector (subclassFingerprint , framework)
      case annotatedFingerprint: AnnotatedFingerprint => AnnotatedFingerprintDetector(annotatedFingerprint, framework)

  lazy val annotatedDetectors: Seq[AnnotatedFingerprintDetector] = detectors
    .filter(_.isInstanceOf[AnnotatedFingerprintDetector])
    .map   (_.asInstanceOf[AnnotatedFingerprintDetector])

  lazy val subclassDetectors : Seq[SubclassFingerprintDetector] = detectors
    .filter(_.isInstanceOf[SubclassFingerprintDetector])
    .map   (_.asInstanceOf[SubclassFingerprintDetector])

  lazy val annotatedDetectorsByName: Map[String, FingerprintDetector.Many] =
    annotatedDetectors.groupBy(_.name).view.mapValues(_.toSet[FingerprintDetector]).toMap

  lazy val subclassDetectorsByName: Map[String, FingerprintDetector.Many] =
    subclassDetectors.groupBy(_.name).view.mapValues(_.toSet[FingerprintDetector]).toMap

  private lazy val classFileFinder: ClassFileFinder =
    output.debug("SbtTestFrameworkDetector", s"detectors: $detectors")
    ClassFileFinder(
      testClasspath = testClasspath.toList.flatten,
      testClassesDirectories = testClassesDirectories.toList.flatten,
      testTaskTemporaryDir = testTaskTemporaryDir
    )

  // Detector based on bootsrappers for JUnit4 on Scala.js and Scala Native.
  // Treat the presence of the bootstrapper for a class as a presence of the JUnit4 annotation on the class.
  private final class BootstrapperDetector(
    annotatedFingerprintDetector: AnnotatedFingerprintDetector,
    bootstrapperClassNameSuffix: String
  ):
    def detect(testClassVisitor: TestClassVisitor): Unit = for
      classNameInternal: String <- testClassVisitor.classNameInternal
      _: File <- classFileFinder.findClassFile(classNameInternal + bootstrapperClassNameSuffix)
    yield
      testClassVisitor.addDetector(annotatedFingerprintDetector)

  private def bootstrapperDetector(
    junit4: NonJvmJUnit4TestFramework,
    bootstrapperClassNameSuffix: String
  ): Option[BootstrapperDetector] = annotatedDetectors
    .find(_.framework.nameSbt == junit4.nameSbt)
    .map(BootstrapperDetector(_, bootstrapperClassNameSuffix))

  private lazy val bootstrapperDetectors: Seq[BootstrapperDetector] = Seq(
    bootstrapperDetector(JUnit4ScalaJS    , "$scalajs$junit$bootstrapper$"    ),
    bootstrapperDetector(JUnit4ScalaNative, "$scalanative$junit$bootstrapper$")
  ).flatten
  
  private def filter(
    className: String,
    detectors: FingerprintDetector.Many
  ): Option[TestClassRun] =
    if detectors.isEmpty then None else
      if detectors.size > 1 then
        output.warn("SbtTestFrameworkDetector", s"Ignoring class $className with multiple detectors: $detectors.")
        None
      else
        val detector: FingerprintDetector = detectors.head
        testFilter.matchClass(className).map: (testFilterMatch: TestFilterMatch) =>
          val (testNames: Array[String], testWildcards: Array[String]) = testFilterMatch match
            case TestFilterMatch.Suite => (Array.empty[String], Array.empty[String])
            case TestFilterMatch.Tests(names, wildcards) => (names.toArray, wildcards.toArray)

          TestClassRun(
            framework = detector.framework,
            className = className,
            fingerprint = detector.fingerprint,
            // Even when a class is singled out by name,
            // `explicitlySpecified` should be `false`;
            // see https://github.com/dubinsky/scalajs-gradle/issues/32
            explicitlySpecified = false,
            testNames = testNames,
            testWildcards = testWildcards
          )
  
  // Called by org.gradle.api.internal.tasks.testing.detection.DefaultTestClassScanner.
  override def processTestClass(relativeFile: RelativeFile): Boolean =
    val testClassRun: Option[TestClassRun] =
      val testClassVisitor: TestClassVisitor = processClassFile(relativeFile.getFile)
      testClassVisitor.className.flatMap((className: String) => filter(
        className = className,
        detectors = testClassVisitor.getApplicableDetectors
      ))

    testClassRun.foreach(testDefinitionProcessor.get.processTestDefinition)
    testClassRun.isDefined
  
  private def processClassFile(classFile: File): TestClassVisitor =
    val testClassVisitor: TestClassVisitor = TestClassVisitor(this, classFile)

    bootstrapperDetectors.foreach(_.detect(testClassVisitor))

    val superTypeDetectors: ClassFileDetectors = testClassVisitor
      .getSuperTypes
      .flatMap(processSuperType)
      .foldLeft(ClassFileDetectors.empty)(_.add(_))

    // Append supertype detectors before method-level annotations so an inherited class-level
    // annotation (such as @RunWith) outranks method-level @Test annotations on a subclass.
    testClassVisitor.appendDetectors(superTypeDetectors)
    testClassVisitor.appendDetectors(testClassVisitor.getMethodDetectors)

    testClassVisitor
  
  private var superTypes: Map[File, ClassFileDetectors] = Map.empty

  private def processSuperType(superType: String): Option[ClassFileDetectors] =
    if SbtTestFrameworkDetector.hierarchyRoots.contains(superType) then None else classFileFinder
      .findClassFile(superType)
      .map((superTypeFile: File) => superTypes.getOrElse(superTypeFile, {
        val detectors: ClassFileDetectors = processClassFile(superTypeFile).getDetectors
        superTypes = superTypes.updated(superTypeFile, detectors)
        detectors
      }))

object SbtTestFrameworkDetector:
  // type hierarchy roots are not tests
  private val hierarchyRoots: Set[String] = Set(
    "scala/AnyRef",
    "java/lang/Object",
  )
