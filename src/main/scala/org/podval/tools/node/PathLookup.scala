package org.podval.tools.node

import java.io.File

object PathLookup:
  def find(command: String, path: String): Option[File] =
    path
      .split(File.pathSeparator)
      .toSeq
      .map(_.trim)
      .filter(_.nonEmpty)
      .map(directory => File(directory, command))
      .find(file => file.isFile && file.canExecute)

  def nodeCommand(windows: Boolean): String = if windows then "node.exe" else "node"

  def npmCommand(windows: Boolean): String = if windows then "npm.cmd" else "npm"
