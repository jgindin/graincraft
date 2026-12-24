package com.jaygindin.graincraft.core.fabrication

import com.jaygindin.graincraft.core.design.GrainMode
import com.jaygindin.graincraft.core.recipe.Recipe
import com.jaygindin.graincraft.core.recipe.Step
import com.jaygindin.graincraft.core.recipe.View
import com.jaygindin.graincraft.core.shop.ShopProfile

/**
 * The recipe's milled parts, in the order it mills them, each with the stock it is cut from.
 *
 * The recipe already merges identical strips into one counted `MilledPart`, so each is one row. A
 * bevelled part's size is its blank's, so the blank is what is bought and milled. On an edge-grain
 * top every strip stands on edge, the boards of a lamination included, so its width is the stock
 * thickness; on a face-grain top every strip lies flat, narrow ones included, so its height is;
 * every other part takes the cheaper orientation.
 */
fun cutListOf(recipe: Recipe, profile: ShopProfile): List<CutPart> =
  recipe.steps
    .filterIsInstance<Step.Mill>()
    .flatMap { it.parts }
    .map { m ->
      cutPart(
          PartSize(m.speciesId, m.width, m.height, m.length, m.laminated),
          m.count,
          m.panelNames,
          orientation(recipe.view),
          profile,
        )
        .copy(bevel = m.bevel)
    }

private fun orientation(view: View): PartOrientation =
  when (view) {
    View.EDGE_GRAIN_TOP -> GrainMode.EDGE_GRAIN
    View.FACE_GRAIN_TOP -> GrainMode.FACE_GRAIN
    View.END_GRAIN_FACE -> GrainMode.END_GRAIN
  }.partOrientation()
