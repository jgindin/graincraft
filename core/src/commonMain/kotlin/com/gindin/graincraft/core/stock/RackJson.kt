package com.gindin.graincraft.core.stock

import com.gindin.graincraft.core.units.Length
import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder

/**
 * The rack file's schema. Every change to its fields bumps it, so an older app that can't keep a
 * new field refuses the file instead of saving it back without that field on every piece.
 */
// Version 2 added relabelFrom. Version 3 added the rack's builds, and a piece's cutAtMillis and
// checkLeftovers.
const val RACK_SCHEMA_VERSION = 3

/** A piece as the file writes it: the size fields sit beside the others, not in an object. */
@Serializable
private class StockPieceFields(
  val id: String,
  val label: PieceLabel,
  val woodId: String,
  val thickness: PieceThickness,
  val width: Length,
  val length: Length,
  val location: String = "",
  val pricePerBoardFoot: Long? = null,
  val note: String = "",
  val addedAtMillis: Long,
  val parentId: String? = null,
  val keptAnyway: Boolean = false,
  val removed: Removal? = null,
  val relabelFrom: PieceLabel? = null,
  val cutAtMillis: Long? = null,
  val checkLeftovers: Boolean = false,
)

internal object StockPieceSerializer : KSerializer<StockPiece> {
  private val fields = StockPieceFields.serializer()

  override val descriptor: SerialDescriptor = SerialDescriptor("StockPiece", fields.descriptor)

  override fun serialize(encoder: Encoder, value: StockPiece) =
    encoder.encodeSerializableValue(
      fields,
      with(value) {
        StockPieceFields(
          id,
          label,
          woodId,
          size.thickness,
          size.width,
          size.length,
          location,
          pricePerBoardFoot,
          note,
          addedAtMillis,
          parentId,
          keptAnyway,
          removed,
          relabelFrom,
          cutAtMillis,
          checkLeftovers,
        )
      },
    )

  override fun deserialize(decoder: Decoder): StockPiece =
    with(decoder.decodeSerializableValue(fields)) {
      StockPiece(
        id,
        label,
        woodId,
        PieceSize(thickness, width, length),
        location,
        pricePerBoardFoot,
        note,
        addedAtMillis,
        parentId,
        keptAnyway,
        removed,
        relabelFrom,
        cutAtMillis,
        checkLeftovers,
      )
    }
}

/**
 * Leaves out a section with no strips, which nothing can be planed or ripped from, so that one in a
 * file doesn't cost the owner the whole lumber list.
 */
internal object FilledSectionsSerializer : KSerializer<List<PlanSection>> {
  private val sections = ListSerializer(PlanSection.serializer())

  override val descriptor: SerialDescriptor = sections.descriptor

  override fun serialize(encoder: Encoder, value: List<PlanSection>) =
    encoder.encodeSerializableValue(sections, value)

  override fun deserialize(decoder: Decoder): List<PlanSection> =
    decoder.decodeSerializableValue(sections).filter { it.strips.isNotEmpty() }
}
