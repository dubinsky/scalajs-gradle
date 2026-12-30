package org.podval.tools.node

enum Os(val hasUname: Boolean = false) derives CanEqual:
  case Android extends Os()
  case Linux   extends Os(hasUname = true)
  case Mac     extends Os()
  case Windows extends Os()
  case Aix     extends Os()
  case FreeBSD extends Os()
  case SunOS   extends Os()

  def is(name: String): Boolean = this match
    case Android | Linux => false
    case Mac     => name.startsWith("Mac")
    case Windows => name.startsWith("Win")
    case Aix     => name.startsWith("AIX") || name.startsWith("Aix")
    case FreeBSD => name.startsWith("Free")
    case SunOS   => name.startsWith("Sun")

object Os:
  private def isLinux(name: String): Boolean = name.startsWith("Lin")

  def get: Os = from(
    System.getProperty("os.name"),
    System.getProperty("java.specification.vendor")
  )

  // Android and Linux share the "Linux" os.name. `from` takes the vendor so a configuration-time
  // caller can pass ProviderFactory.systemProperty instead of System.getProperty.
  def from(osName: String, vendor: String): Os =
    if osName == null then throw IllegalArgumentException("Unsupported Operating System: null")
    else if isLinux(osName) then
      if vendor != null && vendor.contains("Android") then Android else Linux
    else values
      .find(_.is(osName))
      .getOrElse(throw IllegalArgumentException(s"Unsupported Operating System: $osName"))
