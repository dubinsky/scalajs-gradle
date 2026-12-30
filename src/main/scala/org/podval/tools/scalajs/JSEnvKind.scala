package org.podval.tools.scalajs

import org.podval.tools.nonjvm.{Named, TaskOption}

enum JSEnvKind(name: String) extends Named(name) derives CanEqual:
  case NodeJS      extends JSEnvKind("Node.js")
  case JSDOMNodeJS extends JSEnvKind("Node.js+DOM")

object JSEnvKind extends TaskOption.EnumOption[JSEnvKind]("JSEnv"):
  override def default: JSEnvKind = NodeJS
  override def all: Seq[JSEnvKind] = values.toSeq
