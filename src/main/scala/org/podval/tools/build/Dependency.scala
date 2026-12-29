package org.podval.tools.build

import org.podval.tools.util.Strings

trait Dependency:
  override def toString: String = s"$group:$artifact${Strings.prefix("_", backendSuffix)}:$versionDefault"

  def name: String

  def group: String

  def versionDefault: Version

  def artifact: String

  def backendSuffix: Option[String]

  def classifier: Option[String]

  def extension: Option[String]

  final protected def withVersion(
    version: Version.Pre,
    scalaVersion: Option[Version]
  ): DependencyVersion = DependencyVersion(
    dependency = this,
    version = version,
    scalaVersion = scalaVersion
  )
   