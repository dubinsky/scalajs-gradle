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
      .map(entry => unquote(entry.trim, windows))
      .filter(_.nonEmpty)
      .map(directory => File(directory, command))
      .find(executable(_, windows))

  def nodeCommand(windows: Boolean): String = if windows then "node.exe" else "node"

  def npmCommand(windows: Boolean): String = if windows then "npm.cmd" else "npm"

  private def unquote(entry: String, windows: Boolean): String =
    if windows && entry.length >= 2 && entry.head == '"' && entry.last == '"'
    then entry.substring(1, entry.length - 1).trim
    else entry

  // File.canExecute is true for root even when no execute bit is set, while POSIX execute bits
  // alone can be true on a root-owned 0700 file that a non-root user cannot execute.
  // Require both on Unix so neither false positive wins.
  private def executable(file: File, windows: Boolean): Boolean =
    if !file.isFile then false
    else if windows then true
    else if !file.canExecute then false
    else
      try
        val permissions: Set[PosixFilePermission] = Files.getPosixFilePermissions(file.toPath).asScala.toSet
        permissions.contains(PosixFilePermission.OWNER_EXECUTE) ||
          permissions.contains(PosixFilePermission.GROUP_EXECUTE) ||
          permissions.contains(PosixFilePermission.OTHERS_EXECUTE)
      catch
        case _: UnsupportedOperationException => true
        case _: java.io.IOException => false
