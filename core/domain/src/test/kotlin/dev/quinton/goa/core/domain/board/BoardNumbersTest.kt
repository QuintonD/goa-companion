package dev.quinton.goa.core.domain.board

import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import dev.quinton.goa.core.model.board.Hex
import org.junit.Test

/** The tables [BoardGeometry] reads by a hex's number say what the map itself says, on the board and far off it. */
class BoardNumbersTest {
    private fun around(geo: BoardGeometry): List<Hex> {
        val all = geo.spaces.keys + geo.terrain + geo.edge
        return (all.minOf { it.q } - MARGIN..all.maxOf { it.q } + MARGIN).flatMap { q ->
            (all.minOf { it.r } - MARGIN..all.maxOf { it.r } + MARGIN).map { r -> Hex(q, r) }
        }
    }

    private val geometries = (BundledMaps.all + Fixtures.strip(holes = setOf(Hex(4, 2)))).map { BoardGeometry.of(it) }

    @Test
    fun `every hex of the board has its own number, the spaces' first`() {
        for (geo in geometries) {
            val board = geo.spaces.keys + geo.terrain + geo.edge
            assertThat(geo.size).isEqualTo(board.size)
            assertThat(board.map { geo.number(it) }).containsExactlyElementsIn(0 until geo.size)
            assertThat(geo.spaces.keys.map { geo.number(it) }).containsExactlyElementsIn(geo.spaces.keys.indices)
            assertThat(around(geo).filter { geo.number(it) != BoardGeometry.OFF_BOARD }.toSet()).isEqualTo(board)
        }
    }

    @Test
    fun `spaces, Zones, neighbours and distances are the map's own`() {
        for (geo in geometries) {
            for (hex in around(geo)) {
                val at = "${geo.map.id} $hex"
                val space = geo.spaces[hex]
                assertWithMessage(at).that(geo.isSpace(hex)).isEqualTo(space != null)
                assertWithMessage(at).that(geo.isOnBoard(hex))
                    .isEqualTo(space != null || hex in geo.terrain || hex in geo.edge)
                assertWithMessage(at).that(geo.zoneOf(hex)).isEqualTo(space?.zone)
                assertWithMessage(at).that(geo.neighbors(hex)).isEqualTo(HexGrid.neighbors(hex))
                for ((zone, inZone) in geo.zoneSpaces) {
                    val distance = if (space == null) null else inZone.minOf { HexGrid.distance(hex, it) }
                    assertWithMessage("$at to $zone").that(geo.distanceToZone(hex, zone)).isEqualTo(distance)
                }
            }
        }
    }

    private companion object {
        const val MARGIN = 4
    }
}
