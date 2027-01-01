package com.gindin.graincraft.core.stock

import com.gindin.graincraft.core.shop.ShopProfile

/**
 * Releases the claim on a piece that was just edited or removed, when it is gone or its strips
 * can't be cut from it any more. Other claims are not looked at: one that a change in the shop has
 * made too tight stays until the board is planned again.
 */
fun Rack.releaseMisfits(pieceId: String, profile: ShopProfile): Rack {
  val piece = inRack().find { it.id == pieceId }
  return loseClaims(pieceId) { held ->
    when {
      piece == null -> LostReason.REMOVED
      piece.gives(held, profile) -> null
      else -> LostReason.CHANGED
    }
  }
}

/**
 * Whether all that [build] claims can still be cut, from its pieces as they are and in this shop.
 */
fun Rack.claimsFit(build: BoardBuild, profile: ShopProfile): Boolean {
  val inRack = inRack().associateBy { it.id }
  return build.pieces
    .filterValues { it.isClaim }
    .all { (id, held) -> inRack[id]?.gives(held, profile) == true }
}

private fun StockPiece.gives(claim: BuildPiece, profile: ShopProfile): Boolean =
  size.usable(profile).holds(claim.sections, profile.kerf)
