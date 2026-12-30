package org.podval.tools.test.detect

import org.objectweb.asm.{AnnotationVisitor, ClassReader, ClassVisitor, MethodVisitor, Opcodes, Type}
import scala.util.Using
import java.io.{BufferedInputStream, File, FileInputStream}

// Inspired by org.gradle.api.internal.tasks.testing.detection.TestClassVisitor.
object TestClassVisitor:
  private def classNameFromInternal(internalName: String): String = // "org/junit/Test"
    Type.getObjectType(internalName).getClassName
  private def annotationNameFromInternal(internalName: String): String = // "Lorg/junit/Test;"
    Type.getType(internalName).getClassName

  def apply(
    sbtTestFrameworkDetector: SbtTestFrameworkDetector,
    classFile: File
  ): TestClassVisitor =
    val result: TestClassVisitor = new TestClassVisitor(sbtTestFrameworkDetector)

    Using(BufferedInputStream(FileInputStream(classFile)))((classStream: BufferedInputStream) =>
      ClassReader(classStream.readAllBytes)
        .accept(result, ClassReader.SKIP_DEBUG | ClassReader.SKIP_CODE | ClassReader.SKIP_FRAMES)
    ).recover((e: Throwable) =>
      sbtTestFrameworkDetector.output.logThrowable(s"TestClassVisitor: failed to read class file ${classFile.getAbsolutePath}", e)
    )

    result

final class TestClassVisitor private(
  testFrameworkDetector: SbtTestFrameworkDetector
) extends ClassVisitor(Opcodes.ASM9):

  // Mark as abstract - and thus not a test - to begin with,
  // so if class-file reading fails, the class is ignored.
  private var isAbstract: Boolean = true
  private var isModule: Boolean = false
  private var hasPublicNoArgConstructor: Boolean = false

  private var _className: Option[String] = None
  def classNameInternal: Option[String] = _className
  def className: Option[String] = _className.map(TestClassVisitor.classNameFromInternal)

  // Fingerprint may apply to any supertype, not just the superclass.
  private var superTypes: Set[String] = Set.empty
  def getSuperTypes: Set[String] = superTypes

  private var detectors: ClassFileDetectors = ClassFileDetectors.empty
  private var methodDetectors: ClassFileDetectors = ClassFileDetectors.empty

  def addDetector(detector: FingerprintDetector): Unit =
    detectors = detectors.add(detector)

  def appendDetectors(more: ClassFileDetectors): Unit =
    detectors = detectors.append(more)

  def getDetectors: ClassFileDetectors = detectors

  def getMethodDetectors: ClassFileDetectors = methodDetectors

  def getApplicableDetectors: FingerprintDetector.Many =
    if isAbstract
    then Set.empty
    else detectors.getApplicable(isModule, hasPublicNoArgConstructor)

  override def visit(
    version: Int,
    access: Int,
    className: String,
    signature: String,
    superClassName: String,
    interfaces: Array[String]
  ): Unit =
    if className.endsWith("$") then
      isModule = true
      _className = Some(className.init)
    else
      isModule = false
      _className = Option(className)

    isAbstract = (access & Opcodes.ACC_ABSTRACT) != 0

    superTypes = Option(superClassName).toSet ++ Option(interfaces).map(_.toSet).getOrElse(Set.empty)

    superTypes
      .flatMap((superType: String) =>
        testFrameworkDetector.subclassDetectorsByName.getOrElse(
          TestClassVisitor.classNameFromInternal(superType),
          Set.empty
        )
      )
      .foreach(addDetector)

  override def visitAnnotation(desc: String, visible: Boolean): AnnotationVisitor =
    testFrameworkDetector.annotatedDetectorsByName
      .getOrElse(TestClassVisitor.annotationNameFromInternal(desc), Set.empty)
      .foreach(addDetector)
    null

  // Keep method-level annotations below class-level annotations across the hierarchy so a class
  // with an own or inherited @RunWith selects RunWithFingerprint instead of @Test methods.
  private lazy val methodVisitor: MethodVisitor = new MethodVisitor(Opcodes.ASM9):
    override def visitAnnotation(desc: String, visible: Boolean): AnnotationVisitor =
      testFrameworkDetector.annotatedDetectorsByName
        .getOrElse(TestClassVisitor.annotationNameFromInternal(desc), Set.empty)
        .foreach((detector: FingerprintDetector) => methodDetectors = methodDetectors.add(detector))
      null

  override def visitMethod(
    access: Int,
    name: String,
    descriptor: String,
    signature: String,
    exceptions: Array[String]
  ): MethodVisitor =
    if name == "<init>" && descriptor == "()V" && (access & Opcodes.ACC_PUBLIC) != 0 then
      hasPublicNoArgConstructor = true
    if testFrameworkDetector.annotatedDetectorsByName.isEmpty then null else methodVisitor
