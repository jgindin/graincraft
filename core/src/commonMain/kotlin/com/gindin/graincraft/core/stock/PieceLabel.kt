package com.gindin.graincraft.core.stock

import kotlinx.serialization.Serializable

/**
 * A pencil label: a wood code and a number path, written `WAL 14` or, for a piece cut from it, `WAL
 * 14.1`. Labels sort by code, then numerically by each number, a parent before its children.
 */
@Serializable
data class PieceLabel(val code: String, val numbers: List<Int>) : Comparable<PieceLabel> {
  override fun toString(): String = "$code ${numbers.joinToString(".")}"

  fun child(n: Int): PieceLabel = PieceLabel(code, numbers + n)

  override fun compareTo(other: PieceLabel): Int {
    val byCode = code.compareTo(other.code)
    val byNumber = numbers.zip(other.numbers) { a, b -> a.compareTo(b) }.firstOrNull { it != 0 }
    return when {
      byCode != 0 -> byCode
      byNumber != null -> byNumber
      else -> numbers.size.compareTo(other.numbers.size)
    }
  }
}

private const val CUSTOM_LENGTH = 4
private val CUSTOM_CODE = Regex("[A-Z]{2}|[A-Z]{4}")

/**
 * The wood codes labels start with. Catalog codes are exactly three letters and never change, since
 * they are pencilled on boards. Custom codes are two or four letters, so a code added to the
 * catalog later can never clash with a custom code in someone's rack.
 */
object WoodCodes {
  val catalog: Map<String, String> =
    mapOf(
      "hard-maple" to "MAP",
      "ambrosia-maple" to "AMB",
      "black-walnut" to "WAL",
      "american-cherry" to "CHE",
      "white-oak" to "WOK",
      "red-oak" to "ROK",
      "white-ash" to "ASH",
      "hickory" to "HIC",
      "european-beech" to "BEE",
      "yellow-birch" to "BIR",
      "purpleheart" to "PUR",
      "african-padauk" to "PAD",
      "yellowheart" to "YEL",
      "bloodwood" to "BLO",
      "zebrawood" to "ZEB",
      "wenge" to "WEN",
      "sapele" to "SAP",
      "jatoba" to "JAT",
      "teak" to "TEA",
      "bubinga" to "BUB",
      "osage-orange" to "OSA",
      "bocote" to "BOC",
      "eastern-white-pine" to "PIN",
      "western-red-cedar" to "CED",
      "spalted-maple" to "SPM",
      "cocobolo" to "COC",
      "poplar" to "POP",
    )

  fun isValidCustom(code: String): Boolean = CUSTOM_CODE.matches(code)

  /**
   * A four-letter code from the name's first letters, padded with `X`; when that is taken, its last
   * letter, then its last two, run through `A` to `Z` until one is free.
   */
  fun propose(name: String, taken: Set<String>): String {
    val base =
      name.uppercase().filter { it in 'A'..'Z' }.take(CUSTOM_LENGTH).padEnd(CUSTOM_LENGTH, 'X')
    if (base !in taken) return base
    val letters = 'A'..'Z'
    val oneLetter = letters.map { base.take(CUSTOM_LENGTH - 1) + it }
    val twoLetters = letters.flatMap { a -> letters.map { b -> base.take(2) + a + b } }
    return (oneLetter + twoLetters).first { it !in taken }
  }
}
