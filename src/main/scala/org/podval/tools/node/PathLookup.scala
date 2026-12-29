package org.podval.tools.node

import java.io.File
import java.nio.file.Files
import java.nio.file.attribute.PosixFilePermission
import scala.jdk.CollectionConverters.SetHasAsScala

object PathLookup:
  def find(command: String, path: String, windows: Boolean = Os.get == Os.Windows): Option[File] =
    path
      .split(File.pathSeparator)
      .toSeq
      .map(_.trim)
      .filter(_.nonEmpty)
      .map(directory => File(directory, command))
      .find(executable(_, windows))

  def nodeCommand(windows: Boolean): String = if windows then "node.exe" else "node"

  def npmCommand(windows: Boolean): String = if windows then "npm.cmd" else "npm"

  // File.canExecute is true for root even when no execute bit is set.
  // Read the mode bits on Unix so a non-executable PATH entry does not win.
  private def executable(file: File, windows: Boolean): Boolean =
    if !file.isFile then false
    else if windows then true
    else
      try
        val permissions: Set[PosixFilePermission] = Files.getPosixFilePermissions(file.toPath).asScala.toSet
        permissions.contains(PosixFilePermission.OWNER_EXECUTE) ||
          permissions.contains(PosixFilePermission.GROUP_EXECUTE) ||
          permissions.contains(PosixFilePermission.OTHERS_EXECUTE)
      catch
        case _: UnsupportedOperationException => file.canExecute
        case _: java.io.IOException => false
