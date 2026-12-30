package org.podval.tools.test.run

import sbt.testing.{AnnotatedFingerprint, Fingerprint, SubclassFingerprint}

object Fingerprints:
  // I can't rely on the test frameworks implementing `equals()` or `hashCode()` on `Fingerprint`s correctly.
  def equal(left: Fingerprint, right: Fingerprint): Boolean = (left, right) match
    case (left: AnnotatedFingerprint, right: AnnotatedFingerprint) =>
      left.annotationName == right.annotationName &&
      left.isModule == right.isModule
    case (left: SubclassFingerprint, right: SubclassFingerprint) =>
      left.superclassName == right.superclassName &&
      left.isModule == right.isModule &&
      left.requireNoArgConstructor == right.requireNoArgConstructor
    case _ => false

  def hashCode(value: Fingerprint): Int = value match
    case annotated: AnnotatedFingerprint =>
      31 * (31 * 1 + annotated.annotationName.hashCode) + annotated.isModule.hashCode
    case subclass: SubclassFingerprint =>
      31 * (31 * (31 * 2 + subclass.superclassName.hashCode) + subclass.isModule.hashCode) +
        subclass.requireNoArgConstructor.hashCode
    case other =>
      other.hashCode

  def annotated(annotationName: String, isModule: Boolean): AnnotatedFingerprint =
    val name: String = annotationName
    val module: Boolean = isModule
    new AnnotatedFingerprint:
      override val annotationName: String = name
      override val isModule: Boolean = module
      override def toString: String = Fingerprints.toString(this)

  def subclass(
    superclassName: String,
    isModule: Boolean,
    requireNoArgConstructor: Boolean
  ): SubclassFingerprint =
    val name: String = superclassName
    val module: Boolean = isModule
    val noArg: Boolean = requireNoArgConstructor
    new SubclassFingerprint:
      override val superclassName: String = name
      override val isModule: Boolean = module
      override val requireNoArgConstructor: Boolean = noArg
      override def toString: String = Fingerprints.toString(this)

  def toString(value: Fingerprint): String = value match
    case annotated: AnnotatedFingerprint =>
      s"AnnotatedFingerprint(${annotated.annotationName}, isModule=${annotated.isModule})"
    case subclass: SubclassFingerprint =>
      s"SubclassFingerprint(${subclass.superclassName}, isModule=${subclass.isModule}, requireNoArgConstructor=${subclass.requireNoArgConstructor})"
