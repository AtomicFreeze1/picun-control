package io.github.picuncontrol

import io.github.picuncontrol.data.EqLevels
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EqLevelsTest {
  private val flat = List(10) { 0 }
  private val curve = listOf(4, 3, 1, 0, -1, 0, 1, 2, 3, 4)

  @Test fun zeroOffsetsKeepTheCurve() {
    assertEquals(curve, EqLevels.effective(curve, 0, 0, bassLinked = true))
    assertEquals(curve, EqLevels.effective(curve, 0, 0, bassLinked = false))
  }

  @Test fun linkedMasterMovesEveryBandAndIgnoresBass() {
    assertEquals(List(10) { 2 }, EqLevels.effective(flat, 2, -5, bassLinked = true))
  }

  @Test fun independentBassOnlyMovesLowBands() {
    assertEquals(
      listOf(4, 4, 4, 2, 0, 0, 0, 0, 0, 0),
      EqLevels.effective(flat, 0, 4, bassLinked = false),
    )
  }

  @Test fun independentMasterAndBassBlendAt250Hz() {
    // 250 Hz takes half of each: 0.5 * 4 + 0.5 * (-2) = 1
    assertEquals(
      listOf(4, 4, 4, 1, -2, -2, -2, -2, -2, -2),
      EqLevels.effective(flat, -2, 4, bassLinked = false),
    )
  }

  @Test fun effectiveGainsAreClampedAndReported() {
    val out = EqLevels.effective(curve, 4, 0, bassLinked = true)
    assertEquals(listOf(6, 6, 5, 4, 3, 4, 5, 6, 6, 6), out)
    assertTrue(EqLevels.isClipped(curve, 4, 0, bassLinked = true))
    assertFalse(EqLevels.isClipped(curve, 1, 0, bassLinked = true))
  }

  @Test fun baseIsPreservedThroughClipping() {
    // Push far up (clipped), then back to 0: the original curve comes back.
    val up = EqLevels.effective(curve, 6, 0, bassLinked = true)
    assertEquals(listOf(6, 6, 6, 6, 5, 6, 6, 6, 6, 6), up)
    assertEquals(curve, EqLevels.effective(curve, 0, 0, bassLinked = true))
  }

  @Test fun baseForInvertsTheOffset() {
    for (linked in listOf(true, false)) {
      for (i in 0 until 10) {
        val base = EqLevels.baseFor(i, 3, master = -2, bass = 5, bassLinked = linked)
        val back = List(10) { if (it == i) base else 0 }
        assertEquals(3, EqLevels.effective(back, -2, 5, linked)[i])
      }
    }
  }
}
