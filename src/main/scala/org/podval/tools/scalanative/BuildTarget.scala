package org.podval.tools.scalanative

import org.podval.tools.nonjvm.Named

enum BuildTarget(name: String) extends Named(name) derives CanEqual:
  case Application extends BuildTarget("application")
  case LibraryDynamic extends BuildTarget("library-dynamic")
  case LibraryStatic extends BuildTarget("library-static")

object BuildTarget extends Named.Companion[BuildTarget](
  "BuildTarget",
  gradlePropertyName = Some("org.podval.tools.scalanative.buildTarget")
):
  // The link task replaces this with application or library-dynamic from mainClass and isTest.
  override def default: BuildTarget = Application
  override def all: Seq[BuildTarget] = values.toSeq
