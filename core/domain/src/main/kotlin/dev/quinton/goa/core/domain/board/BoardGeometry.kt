package dev.quinton.goa.core.domain.board

import dev.quinton.goa.core.domain.synchronizedOn
import dev.quinton.goa.core.model.board.BoardLane
import dev.quinton.goa.core.model.board.BoardMap
import dev.quinton.goa.core.model.board.BoardSpace
import dev.quinton.goa.core.model.board.BoardZone
import dev.quinton.goa.core.model.board.Hex
import dev.quinton.goa.core.model.board.MinionPiece
import dev.quinton.goa.core.model.board.SpawnKind
import dev.quinton.goa.core.model.board.SpawnPoint
import dev.quinton.goa.core.model.board.ZoneKind
import dev.quinton.goa.core.model.match.Team

/**
 * A [BoardMap] indexed for lookups. Build once per map ([of]); everything here is static map data
 * (pieces live in [dev.quinton.goa.core.model.board.BoardState]).
 */
class BoardGeometry private constructor(val map: BoardMap) {
    val spaces: Map<Hex, BoardSpace> = map.spaces.associateBy { it.hex }
    val terrain: Set<Hex> = map.terrain.toSet()
    val zones: Map<String, BoardZone> = map.zones.associateBy { it.id }
    val lanes: Map<String, BoardLane> = map.lanes.associateBy { it.id }

    /** Spaces per zone id, in map order. */
    val zoneSpaces: Map<String, List<Hex>> = map.spaces.groupBy({ it.zone }, { it.hex })

    /**
     * Zone adjacency (p.17 "Adjacent"): "Two Zones are adjacent if they have at least two nonterrain
     * spaces that are adjacent to each other", i.e. a nonterrain space of one borders a nonterrain
     * space of the other. Static: "Tokens and units have no effect on Zone adjacency" (p.11).
     */
    val adjacentZones: Map<String, Set<String>> = buildMap<String, MutableSet<String>> {
        map.zones.forEach { put(it.id, mutableSetOf()) }
        map.spaces.forEach { space ->
            HexGrid.neighbors(space.hex).forEach { n ->
                val other = spaces[n]?.zone
                if (other != null && other != space.zone) {
                    getOrPut(space.zone) { mutableSetOf() } += other
                    getOrPut(other) { mutableSetOf() } += space.zone
                }
            }
        }
    }

    /**
     * The ring of water around the map: hexes next to a space that are neither spaces nor enclosed
     * terrain. p.19 "Terrain": "Any board space without a full grid outline counts as terrain and is
     * an obstacle, including the water spaces surrounding the board". How far the printed water
     * reaches differs from mat to mat; [APP] the board sandbox draws and targets one ring of it.
     */
    val edge: Set<Hex> = buildSet {
        map.spaces.forEach { space ->
            HexGrid.neighbors(space.hex).forEach { n -> if (n !in spaces && n !in terrain) add(n) }
        }
    }

    /*
     * Every hex of the board numbered once, the spaces first (in map order), then the terrain and the water ring:
     * the rules ask "is this a space, whose Zone is it" for every hex of every path, and a number read from a
     * table costs a fraction of hashing the hex. [numbers] covers the rectangle around the board, row by row.
     */
    private val board: List<Hex> = (spaces.keys + terrain + edge).toList()
    private val minQ: Int = board.minOfOrNull { it.q } ?: 0
    private val minR: Int = board.minOfOrNull { it.r } ?: 0
    private val columns: Int = (board.maxOfOrNull { it.q } ?: 0) - minQ + 1
    private val rows: Int = (board.maxOfOrNull { it.r } ?: 0) - minR + 1
    private val numbers: IntArray = IntArray(columns * rows) { OFF_BOARD }.also { table ->
        board.forEachIndexed { i, hex -> table[(hex.r - minR) * columns + hex.q - minQ] = i }
    }
    private val zoneByNumber: Array<String> = Array(spaces.size) { spaces.getValue(board[it]).zone }
    private val neighborsByNumber: List<List<Hex>> = board.map { HexGrid.neighbors(it) }

    /** How many hexes the board has: [number] is below it. */
    val size: Int get() = board.size

    /** The number of [hex] on this board (0 until [size]; a space's is below every other's), or [OFF_BOARD]. */
    fun number(hex: Hex): Int {
        val q = hex.q - minQ
        val r = hex.r - minR
        return if (q in 0 until columns && r in 0 until rows) numbers[r * columns + q] else OFF_BOARD
    }

    /** [HexGrid.neighbors], from a table for the hexes of the board. */
    fun neighbors(hex: Hex): List<Hex> {
        val i = number(hex)
        return if (i == OFF_BOARD) HexGrid.neighbors(hex) else neighborsByNumber[i]
    }

    fun isSpace(hex: Hex): Boolean = number(hex) in zoneByNumber.indices

    fun isTerrain(hex: Hex): Boolean = hex in terrain

    /** A space, an enclosed terrain hex or the water ring around the map ([edge]): what the app draws. */
    fun isOnBoard(hex: Hex): Boolean = number(hex) != OFF_BOARD

    fun zoneOf(hex: Hex): String? {
        val i = number(hex)
        return if (i in zoneByNumber.indices) zoneByNumber[i] else null
    }

    /**
     * Hexes from the space [hex] to the nearest space of [zone] (0 inside it), from a table built once per map;
     * null when [hex] is not a space or [zone] has no spaces (the caller works it out).
     */
    fun distanceToZone(hex: Hex, zone: String): Int? {
        val i = number(hex)
        return if (i in zoneByNumber.indices) zoneDistances()[zone]?.get(i) else null
    }

    /** Built on first use (a race builds equal tables twice; no `by lazy`, which costs a reference per read on JS). */
    @kotlin.concurrent.Volatile
    private var zoneDistanceTable: Map<String, IntArray>? = null

    /** Per Zone, the distance of each space by its [number]. */
    private fun zoneDistances(): Map<String, IntArray> {
        zoneDistanceTable?.let { return it }
        val table = zoneSpaces.mapValues { (zone, inZone) ->
            IntArray(zoneByNumber.size) { i ->
                if (zoneByNumber[i] == zone) 0 else inZone.minOf { HexGrid.distance(board[i], it) }
            }
        }
        zoneDistanceTable = table
        return table
    }

    fun throneZone(team: Team): String? = map.zones.firstOrNull { it.kind == ZoneKind.THRONE && it.team == team }?.id

    /** Hero spawn points of [team], in map order. */
    fun heroSpawns(team: Team): List<Hex> =
        map.spaces.filter { it.spawn == SpawnPoint(team, SpawnKind.HERO) }.map { it.hex }

    /** Minion spawn points in [zoneId], in map order. */
    fun minionSpawns(zoneId: String): List<BoardSpace> =
        map.spaces.filter { space -> space.zone == zoneId && space.spawn?.kind?.minion != null }

    /** Lanes whose Zones include [zoneId]. */
    fun lanesThrough(zoneId: String): List<BoardLane> = map.lanes.filter { zoneId in it.zones }

    /**
     * The Lane [minion] is bound to (p.20): its own [MinionPiece.lane]; else the only Lane of a
     * single-lane map; else, for a minion on the board, the one Lane through its Zone. Null when
     * that is still unknown (a hand-added minion in the tray, or one in a Zone shared by both Lanes).
     */
    fun laneOf(minion: MinionPiece): String? {
        minion.lane?.takeIf { it in lanes }?.let { return it }
        if (map.lanes.size == 1) return map.lanes.single().id
        val zone = minion.at?.let(::zoneOf) ?: return null
        return lanesThrough(zone).singleOrNull()?.id
    }

    companion object {
        /** [number] of a hex that is no part of the board. */
        const val OFF_BOARD: Int = -1

        private val cache = HashMap<String, BoardGeometry>()

        /** The geometry of [map], built once per loaded map instance. */
        fun of(map: BoardMap): BoardGeometry = synchronizedOn(cache) {
            cache[map.id]?.takeIf { it.map === map } ?: BoardGeometry(map).also { cache[map.id] = it }
        }
    }
}
