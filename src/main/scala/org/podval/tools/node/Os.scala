package org.podval.tools.node

trait Os derives CanEqual:
  def hasUname: Boolean = false
  def libraryExtension: String = "so"
  def is(name: String): Boolean

object Os:
  private def isLinux(name: String): Boolean = name.startsWith("Lin")

  // Android and Linux share the "Linux" os.name. `from` takes the vendor so a configuration-time
  // caller can pass ProviderFactory.systemProperty instead of System.getProperty.
  case object Android extends Os:
    override def is(name: String): Boolean = false

  case object Linux extends Os:
    override def is(name: String): Boolean = false
    override def hasUname: Boolean = true

  case object Mac extends Os:
    override def is(name: String): Boolean = name.startsWith("Mac")
    override def libraryExtension: String = "dylib"

  case object Windows extends Os:
    override def is(name: String): Boolean = name.startsWith("Win")
    override def libraryExtension: String = "dll"

  case object Aix extends Os:
    override def is(name: String): Boolean = name.startsWith("AIX") || name.startsWith("Aix")

  case object FreeBSD extends Os:
    override def is(name: String): Boolean = name.startsWith("Free")

  case object SunOS extends Os:
    override def is(name: String): Boolean = name.startsWith("Sun")

  val values: Seq[Os] = Seq(Android, Linux, Mac, Windows, Aix, FreeBSD, SunOS)
  
  def get: Os = from(
    System.getProperty("os.name"),
    System.getProperty("java.specification.vendor")
  )

  def from(osName: String, vendor: String): Os =
    if osName == null then throw IllegalArgumentException("Unsupported Operating System: null")
    else if isLinux(osName) then
      if vendor != null && vendor.contains("Android") then Android else Linux
    else values
      .find(_.is(osName))
      .getOrElse(throw IllegalArgumentException(s"Unsupported Operating System: $osName"))
