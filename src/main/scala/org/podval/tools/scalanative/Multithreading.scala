package org.podval.tools.scalanative

import org.podval.tools.nonjvm.{Named, TaskOption}

enum Multithreading(name: String) extends Named(name) derives CanEqual:
  case Detect extends Multithreading("detect")
  case True   extends Multithreading("true")
  case False  extends Multithreading("false")

  def toOption: Option[Boolean] = this match
    case Multithreading.Detect => None
    case Multithreading.True   => Some(true)
    case Multithreading.False  => Some(false)

object Multithreading extends TaskOption.EnumOption[Multithreading](
  "Multithreading",
  ScalaNativeOptions.namespace,
  property = "multithreading"
):
  override def default: Multithreading = Detect
  override def all: Seq[Multithreading] = values.toSeq
