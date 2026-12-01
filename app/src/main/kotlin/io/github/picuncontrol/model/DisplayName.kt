package io.github.picuncontrol.model

/**
 * Consistent spelling of product names for display.
 *
 * Headsets and the vendor catalogue spell names inconsistently ("picun F8Max",
 * "picun W3pro", "picun anc-05max", "EF-01MAX"). Shown to the user they become
 * "Picun F8 Max", "Picun W3 Pro", "Picun ANC-05 Max", "EF-01 Max".
 * Only the displayed text changes; names sent to or stored on the device are untouched.
 */
object DisplayName {
  private val SPACES = Regex("\\s+")
  private val BRAND = Regex("^picun\\b", RegexOption.IGNORE_CASE)
  private val ANC = Regex("\\banc-", RegexOption.IGNORE_CASE)

  /** "F8Max" / "W3pro" / "01MAX": a model number directly followed by a tier word. */
  private val TIER = Regex("(?<=\\d)(max|pro|ultra)(?=\\d*(\\b|\\(|$))", RegexOption.IGNORE_CASE)

  fun pretty(raw: String): String {
    var name = raw.trim().replace(SPACES, " ")
    if (name.isEmpty()) return name
    name = BRAND.replace(name, "Picun")
    name = ANC.replace(name, "ANC-")
    name = TIER.replace(name) { m -> " " + m.value.lowercase().replaceFirstChar(Char::uppercaseChar) }
    return name
  }
}
