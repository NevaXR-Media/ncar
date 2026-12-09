package com.nevaxr.foundation.car

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class NCarAmbientLightTest {
  @Test fun hardwareCodeLookupRejectsUnknownValues() {
    assertEquals(NToggAmbientColor.NO_COLOR, NToggAmbientColor.fromCode(0))
    assertEquals(NToggAmbientColor.BLUE, NToggAmbientColor.fromCode(6))
    assertEquals(NToggAmbientColor.WHITE, NToggAmbientColor.fromCode(8))
    assertNull(NToggAmbientColor.fromCode(-1))
    assertNull(NToggAmbientColor.fromCode(9))
  }

  @Test fun paletteUsesHardwareCodes() {
    listOf("#000000", "#40E0D0", "#FFA500", "#FFFF00", "#800080", "#FF0000", "#0000FF", "#008000", "#FFFFFF")
      .forEachIndexed { code, hex -> assertEquals(code, NCarSpecTogg.nearestAmbientColor(hex).code) }
  }
  @Test fun arbitraryHexUsesNearestSupportedColor() {
    assertEquals(5, NCarSpecTogg.nearestAmbientColor("#F81008").code)
    assertEquals(1, NCarSpecTogg.nearestAmbientColor("#41DFCF").code)
    assertEquals(6, NCarSpecTogg.nearestAmbientColor("#0000F0").code)
  }
  @Test fun existingHexFormatsAndOffFallbackArePreserved() {
    assertEquals(5, NCarSpecTogg.nearestAmbientColor(" #f00 ").code)
    assertEquals(5, NCarSpecTogg.nearestAmbientColor("#FFFF0000").code)
    assertEquals(0, NCarSpecTogg.nearestAmbientColor("invalid").code)
  }
}
