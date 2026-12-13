package com.jaygindin.graincraft.core.design

private const val LETTER_WIDTH = 5
private const val LETTER_HEIGHT = 7
private const val HEART_WIDTH = 7

/** The most letters the initials picture holds. */
const val MAX_INITIALS = 3

/**
 * The letters of [text] that the font draws: upper-cased, only `A` to `Z` kept (digits, spaces and
 * accented letters are dropped), and cut to [max].
 */
fun initialsLetters(text: String, max: Int): String =
  text.uppercase().filter { it in 'A'..'Z' }.take(max)

/** [text] as initials, up to three letters a column apart, or null when no letter is left. */
fun initialsMotif(text: String): Motif? {
  val letters = initialsLetters(text, MAX_INITIALS)
  if (letters.isEmpty()) return null
  return Motif(joined(letters.map { glyph(it) }), tiled = false)
}

/** One letter from each of [first] and [second] with a heart between, or null if either is none. */
fun initialsAndHeartMotif(first: String, second: String): Motif? {
  val a = initialsLetters(first, 1).firstOrNull()
  val b = initialsLetters(second, 1).firstOrNull()
  return if (a == null || b == null) {
    null
  } else {
    Motif(joined(listOf(glyph(a), HEART_ROWS, glyph(b))), tiled = false)
  }
}

private fun glyph(letter: Char): List<String> = checkNotNull(FONT[letter])

/** Rows of the glyphs side by side with one background column between neighbours. */
private fun joined(glyphs: List<List<String>>): List<String> =
  List(LETTER_HEIGHT) { row -> glyphs.joinToString(".") { it[row] } }

// Rows 0-5 are the heart and row 6 is blank, so it stands level with the letters' tops.
private val HEART_ROWS =
  listOf(".XX.XX.", "XXXXXXX", "XXXXXXX", ".XXXXX.", "..XXX..", "...X...", ".".repeat(HEART_WIDTH))

private fun letter(vararg rows: String): List<String> {
  require(rows.size == LETTER_HEIGHT && rows.all { it.length == LETTER_WIDTH })
  return rows.toList()
}

// A plain 5 x 7 LCD-style face, strokes one cell wide, drawn as the paint canvas shows the board.
private val FONT: Map<Char, List<String>> =
  mapOf(
    'A' to letter(".XXX.", "X...X", "X...X", "XXXXX", "X...X", "X...X", "X...X"),
    'B' to letter("XXXX.", "X...X", "X...X", "XXXX.", "X...X", "X...X", "XXXX."),
    'C' to letter(".XXX.", "X...X", "X....", "X....", "X....", "X...X", ".XXX."),
    'D' to letter("XXXX.", "X...X", "X...X", "X...X", "X...X", "X...X", "XXXX."),
    'E' to letter("XXXXX", "X....", "X....", "XXXX.", "X....", "X....", "XXXXX"),
    'F' to letter("XXXXX", "X....", "X....", "XXXX.", "X....", "X....", "X...."),
    'G' to letter(".XXX.", "X...X", "X....", "X.XXX", "X...X", "X...X", ".XXX."),
    'H' to letter("X...X", "X...X", "X...X", "XXXXX", "X...X", "X...X", "X...X"),
    'I' to letter("XXXXX", "..X..", "..X..", "..X..", "..X..", "..X..", "XXXXX"),
    'J' to letter("..XXX", "...X.", "...X.", "...X.", "...X.", "X..X.", ".XX.."),
    'K' to letter("X...X", "X..X.", "X.X..", "XX...", "X.X..", "X..X.", "X...X"),
    'L' to letter("X....", "X....", "X....", "X....", "X....", "X....", "XXXXX"),
    'M' to letter("X...X", "XX.XX", "X.X.X", "X.X.X", "X...X", "X...X", "X...X"),
    'N' to letter("X...X", "XX..X", "X.X.X", "X..XX", "X...X", "X...X", "X...X"),
    'O' to letter(".XXX.", "X...X", "X...X", "X...X", "X...X", "X...X", ".XXX."),
    'P' to letter("XXXX.", "X...X", "X...X", "XXXX.", "X....", "X....", "X...."),
    'Q' to letter(".XXX.", "X...X", "X...X", "X...X", "X.X.X", "X..X.", ".XX.X"),
    'R' to letter("XXXX.", "X...X", "X...X", "XXXX.", "X.X..", "X..X.", "X...X"),
    'S' to letter(".XXXX", "X....", "X....", ".XXX.", "....X", "....X", "XXXX."),
    'T' to letter("XXXXX", "..X..", "..X..", "..X..", "..X..", "..X..", "..X.."),
    'U' to letter("X...X", "X...X", "X...X", "X...X", "X...X", "X...X", ".XXX."),
    'V' to letter("X...X", "X...X", "X...X", "X...X", "X...X", ".X.X.", "..X.."),
    'W' to letter("X...X", "X...X", "X...X", "X.X.X", "X.X.X", "XX.XX", "X...X"),
    'X' to letter("X...X", "X...X", ".X.X.", "..X..", ".X.X.", "X...X", "X...X"),
    'Y' to letter("X...X", "X...X", ".X.X.", "..X..", "..X..", "..X..", "..X.."),
    'Z' to letter("XXXXX", "....X", "...X.", "..X..", ".X...", "X....", "XXXXX"),
  )
