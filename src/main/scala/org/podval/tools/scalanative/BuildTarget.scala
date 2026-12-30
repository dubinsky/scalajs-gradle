package org.podval.tools.scalanative

import org.podval.tools.nonjvm.{Named, TaskOption}

enum BuildTarget(name: String) extends Named(name) derives CanEqual:
  case Application extends BuildTarget("application")
  case LibraryDynamic extends BuildTarget("library-dynamic")
  case LibraryStatic extends BuildTarget("library-static")

object BuildTarget extends TaskOption.EnumOption[BuildTarget](
  "BuildTarget",
  ScalaNativeOptions.namespace,
  property = "buildTarget"
):
  // The link task replaces this with application or library-dynamic from mainClass and isTest.
  override def default: BuildTarget = Application
  override def all: Seq[BuildTarget] = values.toSeq
