package org.podval.tools.test.detect

object ClassFileDetectors:
  val empty: ClassFileDetectors = ClassFileDetectors(List.empty)

final class ClassFileDetectors private(private val detectors: List[FingerprintDetector.Many]):
  def add(detector: FingerprintDetector): ClassFileDetectors = ClassFileDetectors(
    if detectors.isEmpty
    then List(Set(detector))
    else List(detectors.head ++ Set(detector)) ++ detectors.tail
  )

  def append(more: ClassFileDetectors): ClassFileDetectors = ClassFileDetectors(
    detectors ++ more.detectors
  )

  def add(that: ClassFileDetectors): ClassFileDetectors = ClassFileDetectors(
    this.detectors.zipAll(that.detectors, Set.empty, Set.empty).map(_ ++ _)
  )

  // Returns detectors closest to the class in the hierarchy.
  // For non-module classes, honor SubclassFingerprint.requireNoArgConstructor.
  def getApplicable(isModule: Boolean, hasPublicNoArgConstructor: Boolean): FingerprintDetector.Many = detectors
    .map(_.filter(detector =>
      detector.isModule == isModule &&
      (isModule || !detector.requireNoArgConstructor || hasPublicNoArgConstructor)
    ))
    .find(_.nonEmpty)
    .getOrElse(Set.empty)
