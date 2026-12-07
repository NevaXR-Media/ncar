package com.nevaxr.foundation.car

/** Togg's supported ambient palette. Codes are explicit vendor values, never enum ordinals. */
enum class NToggAmbientColor(
  val code: Int,
  val hex: String,
  val color: NCarAmbientColor,
) {
  NO_COLOR(0, "#000000", NCarAmbientColor.NONE),
  TURQUOISE(1, "#40E0D0", NCarAmbientColor.TURQUOISE),
  ORANGE(2, "#FFA500", NCarAmbientColor.ORANGE),
  YELLOW(3, "#FFFF00", NCarAmbientColor.YELLOW),
  PURPLE(4, "#800080", NCarAmbientColor.PURPLE),
  RED(5, "#FF0000", NCarAmbientColor.RED),
  BLUE(6, "#0000FF", NCarAmbientColor.BLUE),
  GREEN(7, "#008000", NCarAmbientColor.GREEN),
  WHITE(8, "#FFFFFF", NCarAmbientColor.WHITE);

  companion object {
    fun fromCode(code: Int): NToggAmbientColor? = entries.firstOrNull { it.code == code }
  }
}
