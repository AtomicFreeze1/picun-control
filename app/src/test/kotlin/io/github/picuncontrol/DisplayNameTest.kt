package io.github.picuncontrol

import io.github.picuncontrol.model.DisplayName
import org.junit.Assert.assertEquals
import org.junit.Test

class DisplayNameTest {
  private fun check(expected: String, raw: String) = assertEquals(expected, DisplayName.pretty(raw))

  @Test fun brandIsCapitalised() {
    check("Picun F8 Max", "picun F8Max")
    check("Picun A2", "picun A2")
    check("Picun H9", "Picun H9")
  }

  @Test fun tierWordsAreSeparatedAndCapitalised() {
    check("Picun W3 Pro", "picun W3pro")
    check("Picun NC60 Max", "picun NC60Max")
    check("EF-01 Max", "EF-01MAX")
    check("QW-10 Pro", "QW-10Pro")
    check("Picun F8 Pro(leakage)", "picun F8Pro(leakage)")
  }

  @Test fun ancModelsAreUpperCase() {
    check("Picun ANC-05 Max", "picun anc-05max")
    check("ANC-02 Pro", "ANC-02pro")
    check("Picun ANC-05 Ultra", "Picun anc-05 Ultra")
  }

  @Test fun alreadyCorrectNamesStayUnchanged() {
    check("Picun F8 Max2", "picun F8 Max2")
    check("Picun F6 Ultra", "picun F6 Ultra")
    check("Picun 05Elite", "picun 05Elite")
    check("Solo6", "Solo6")
    check("My headphones", "  My   headphones ")
    check("", "")
  }
}
