package com.gindin.graincraft.core.stock

import com.gindin.graincraft.core.shop.ShopProfile
import com.gindin.graincraft.core.units.Length
import com.gindin.graincraft.core.units.Nominal
import com.gindin.graincraft.core.units.sum
import kotlin.random.Random

private val CODES =
  mapOf(
    "black-walnut" to "WAL",
    "hard-maple" to "MAP",
    "american-cherry" to "CHE",
    "purpleheart" to "PUR",
    "african-padauk" to "PAD",
    "white-oak" to "OAK",
  )

/** The lumber each of [RealDesigns] is planned from: two racks made for it, and two for all. */
object RealRacks {
  private fun inch(w: Int, n: Int = 0, d: Int = 1) = Length.inches(w, n, d)

  /**
   * By name, in the order they are in the table of plans. The short rack lacks the largest board of
   * each wood.
   */
  fun of(strips: List<StripNeed>, shop: ShopProfile): Map<String, List<StockPiece>> {
    val enough = justEnough(strips, shop)
    return mapOf(
      "enough" to enough,
      "short" to
        enough -
          enough.groupBy { it.woodId }.values.map { ofWood -> ofWood.maxBy { it.size.volume() } },
      "mixed" to mixed,
      "large" to large,
    )
  }

  /**
   * Boards that [strips] have been laid out on, so all of them can be cut. The layout is made
   * without the planner: each board gets the next strips of a shuffled pile that share a thickness,
   * in up to three sections up to 7" wide, and is then hardly larger than they need.
   */
  private fun justEnough(strips: List<StripNeed>, shop: ShopProfile): List<StockPiece> {
    val random = Random(strips.size)
    return strips
      .groupBy { it.woodId }
      .toList()
      .sortedByDescending { it.second.size }
      .flatMap { (wood, ofWood) ->
        ofWood
          .shuffled(random)
          .groupBy { thinnest(it, shop) }
          .flatMap { (thickness, pile) -> boardsFor(pile, thickness, shop, random) }
          .mapIndexed { i, size -> piece("e-$wood-$i", wood, i + 1, size) }
      }
  }

  /**
   * The thinnest rough lumber that the strip can be cut from, ripped as narrow as that allows. A
   * strip thicker than any is cut from a blank glued up for it.
   */
  private fun thinnest(strip: StripNeed, shop: ShopProfile): Pair<PieceThickness, Way> {
    val fitting =
      strip.ways().flatMap { way ->
        shop.surfacedThickness.filterValues { it >= way.thickness }.keys.map { it to way }
      }
    val (nominal, way) =
      fitting.minWithOrNull(compareBy({ it.second.rip }, { it.first.nominalThickness }))
        ?: return strip.ways().first().let { PieceThickness.Surfaced(it.thickness) to it }
    return PieceThickness.Rough(nominal) to way
  }

  private fun boardsFor(
    pile: List<StripNeed>,
    lumber: Pair<PieceThickness, Way>,
    shop: ShopProfile,
    random: Random,
  ): List<PieceSize> {
    val (thickness, way) = lumber
    val beside = maxOf(1, ((inch(7) + shop.kerf) / (way.rip + shop.kerf)).toInt())
    return pile.chunked(beside).chunkedAtRandom(random).map { sections ->
      val across = sections.maxOf { it.size }
      val spare = inch(0, random.nextInt(1, 7), 8)
      PieceSize(
        thickness,
        way.rip * across + shop.kerf * (across - 1) + shop.roughEdgeAllowance + spare,
        sections.map { it.maxOf(StripNeed::length) }.sum() +
          shop.kerf * (sections.size - 1) +
          spare * 2,
      )
    }
  }

  private fun <T> List<T>.chunkedAtRandom(random: Random): List<List<T>> = buildList {
    var rest = this@chunkedAtRandom
    while (rest.isNotEmpty()) {
      val n = random.nextInt(1, 4)
      add(rest.take(n))
      rest = rest.drop(n)
    }
  }

  private fun piece(id: String, wood: String, label: Int, size: PieceSize) =
    PlanExamples.piece(id, PieceLabel(CODES.getValue(wood), listOf(label)), wood, size)

  /** A shop's shelf: a few long rough boards, shorter ones, and what earlier boards left. */
  val mixed: List<StockPiece> = shelf(seed = 49, walnut = 9, maple = 8, cherry = 7, others = 2)

  /** Years of them. */
  val large: List<StockPiece> = shelf(seed = 200, walnut = 65, maple = 55, cherry = 44, others = 12)

  private fun shelf(
    seed: Int,
    walnut: Int,
    maple: Int,
    cherry: Int,
    others: Int,
  ): List<StockPiece> {
    val random = Random(seed)
    val counts = CODES.keys.zip(listOf(walnut, maple, cherry, others, others, others))
    return counts.flatMap { (wood, count) ->
      List(count) { i -> piece("s-$wood-$i", wood, i + 1, lumber(random)) }
    }
  }

  private fun lumber(random: Random): PieceSize {
    val rough = PieceThickness.Rough(Nominal.entries.random(random))
    fun eighths(from: Int, until: Int) = inch(0, random.nextInt(from, until), 8)
    return when (random.nextInt(6)) {
      0 -> PieceSize(rough, eighths(44, 81), inch(random.nextInt(72, 120)))
      1,
      2 -> PieceSize(rough, eighths(28, 65), inch(random.nextInt(24, 60)))
      3 -> PieceSize(rough, eighths(20, 65), inch(random.nextInt(10, 24)))
      else -> {
        val thickness = inch(0, random.nextInt(10, 29), 16)
        val length = eighths(80, 300)
        PieceSize(PieceThickness.Surfaced(thickness), eighths(7, 45), length)
      }
    }
  }
}
