package org.podval.tools.node

import scala.sys.process.{Process, ProcessLogger}

object Exec:
  def apply(command: Seq[String]): String = Process(command)
    .!!(ProcessLogger(_ => ())) // Note: discard error output
    .trim
