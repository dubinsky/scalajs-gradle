package org.podval.tools.node

import java.security.MessageDigest

object NodeSetupStamp:
  def lines(
    nodeVersion: String,
    modules: List[String],
    devModules: List[String],
    packageJsonSha256: String,
    packageLockSha256: Option[String] = None
  ): Seq[String] =
    Seq(s"node $nodeVersion") ++
      modules.sorted.map(module => s"module $module") ++
      devModules.sorted.map(module => s"devModule $module") ++
      Seq(s"packageJson $packageJsonSha256") ++
      packageLockSha256.map(hash => s"packageLock $hash")

  def sha256(bytes: Array[Byte]): String =
    MessageDigest.getInstance("SHA-256").digest(bytes).map(byte => f"${byte & 0xff}%02x").mkString

  def matches(
    existingLines: Seq[String],
    desiredLines: Seq[String],
    packageJsonExists: Boolean,
    nodeModulesExists: Boolean
  ): Boolean =
    packageJsonExists && nodeModulesExists && existingLines == desiredLines
