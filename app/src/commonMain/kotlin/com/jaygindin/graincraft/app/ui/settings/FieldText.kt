package com.jaygindin.graincraft.app.ui.settings

import com.jaygindin.graincraft.app.sync.SyncPaths
import com.jaygindin.graincraft.app.ui.shop.FLATTENING_LABELS
import com.jaygindin.graincraft.core.design.FlatteningMethod
import com.jaygindin.graincraft.core.sync.FieldChoice
import com.jaygindin.graincraft.core.units.FractionPrecision
import com.jaygindin.graincraft.core.units.Length
import com.jaygindin.graincraft.core.units.LengthUnit
import com.jaygindin.graincraft.core.units.Nominal
import com.jaygindin.graincraft.core.units.UnitFormatter
import kotlin.math.roundToInt
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull

private const val PERCENT = 100

// As the Shop and Settings screens name them, by their names in the files.
private val LABELS =
  mapOf(
    "kerf" to "Saw kerf",
    "crosscutMaxWidth" to "Crosscut capacity",
    "maxBladeTiltDegrees" to "Blade tilt",
    "maxCutDepth" to "Cut depth",
    "planerMaxWidth" to "Planer width",
    "drumSanderMaxWidth" to "Drum sander width",
    "endGrainFlattening" to "End-grain flattening method",
    "panelFlattenAllowance" to "Panel flattening allowance",
    "edgeGrainFlattenAllowance" to "Edge-grain flattening allowance",
    "resawMaxHeight" to "Resaw height",
    "bandsawKerf" to "Bandsaw kerf",
    "resawCleanup" to "Resaw cleanup",
    "endTrim" to "End trim",
    "edgeTrimPerSide" to "Side trim (each side)",
    "minPanelLength" to "Minimum panel length",
    "millingWaste" to "Milling waste",
    "roughEdgeAllowance" to "Rough edge allowance",
    "shortestWorthKeeping" to "Shortest piece worth keeping",
    "glue" to "Glue",
    "units" to "Units",
    "precision" to "Fraction precision",
  )

/** The name of the shop or app setting at [path] in its file. */
internal fun fieldLabel(path: List<String>): String {
  val entry = path.getOrNull(1)
  return when (path.first()) {
    "endGrainFlattenAllowance" ->
      "End-grain allowance (${FlatteningMethod.entries.find { it.name == entry }.label})"
    "surfacedThickness" ->
      "Surfaced ${Nominal.entries.find { it.name == entry }?.label ?: entry} stock"
    else -> LABELS[path.first()] ?: path.first()
  }
}

private val FlatteningMethod?.label: String
  get() = FLATTENING_LABELS[this].orEmpty()

/**
 * The kept and the dropped value of [choice], as the screens show them. Lengths the owner's
 * precision would round are shown finer, or 1/8" and 3/32" could read the same.
 */
internal fun fieldValues(choice: FieldChoice, formatter: UnitFormatter): Pair<String, String> {
  val lengths =
    listOfNotNull(lengthOf(choice.path, choice.kept), lengthOf(choice.path, choice.dropped))
  val format = exactFormat(lengths, formatter)
  return fieldValue(choice.path, choice.kept, format) to
    fieldValue(choice.path, choice.dropped, format)
}

private fun exactFormat(lengths: List<Length>, formatter: UnitFormatter): (Length) -> String {
  fun exactIn(precision: FractionPrecision) = lengths.all {
    it.nanometres % (Length.NM_PER_INCH / precision.denominator) == 0L
  }
  val fine = UnitFormatter(LengthUnit.INCH, FractionPrecision.THIRTY_SECOND)
  return when {
    formatter.unit == LengthUnit.MILLIMETRE ->
      if (lengths.map(formatter::format).distinct().size == lengths.size) formatter::format
      else fine::formatPrecise
    exactIn(formatter.precision) -> formatter::format
    exactIn(FractionPrecision.THIRTY_SECOND) -> fine::format
    else -> fine::formatPrecise
  }
}

private val NOT_LENGTHS =
  setOf("endGrainFlattening", "millingWaste", "maxBladeTiltDegrees", "units", "precision", "glue")

private fun lengthOf(path: List<String>, value: JsonElement): Length? =
  if (path.first() in NOT_LENGTHS) null else value.jsonPrimitive.longOrNull?.let(::Length)

private fun fieldValue(
  path: List<String>,
  value: JsonElement,
  format: (Length) -> String,
): String {
  if (value is JsonNull) return "none"
  val text = value.jsonPrimitive.content
  return when (path.first()) {
    "endGrainFlattening" -> FlatteningMethod.entries.find { it.name == text }.label
    "millingWaste" -> "${((value.jsonPrimitive.doubleOrNull ?: 0.0) * PERCENT).roundToInt()}%"
    "maxBladeTiltDegrees" -> "${text.removeSuffix(".0")}°"
    "units" -> if (text == LengthUnit.MILLIMETRE.name) "Metric" else "Imperial"
    "precision" -> if (text == "SIXTEENTH") "1/16\"" else "1/32\""
    else -> lengthOf(path, value)?.let(format) ?: text
  }
}

/** What the file at [path] holds, as in "sync your …". */
internal fun fileLabel(path: String): String =
  when (path) {
    SyncPaths.SHOP -> "shop setup"
    SyncPaths.WOODS -> "custom woods"
    SyncPaths.SETTINGS -> "settings"
    SyncPaths.RACK -> "rack"
    else -> "boards"
  }

/** The names of what changed, the first few in full. */
internal fun namesOf(path: String, choices: List<FieldChoice>, woodName: (String) -> String?) =
  when (path) {
    SyncPaths.WOODS -> choices.map { woodName(it.path.first()) ?: "a custom wood" }.distinct()
    SyncPaths.RACK -> choices.map { it.path.first() }.distinct()
    else -> choices.map { fieldLabel(it.path) }
  }
