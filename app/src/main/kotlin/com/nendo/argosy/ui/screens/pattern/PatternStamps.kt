package com.nendo.argosy.ui.screens.pattern

import com.nendo.argosy.domain.model.PatternDrawing
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin

private const val SIDE = PatternDrawing.SIDE
private const val PLAIN_SIDE = 16
private const val MIDDLE = (PLAIN_SIDE - 1) / 2f

/**
 * A ready-made shape of [width] by [height] cells, [cells] being the filled ones.
 */
class PatternStamp(val width: Int, val height: Int, val cells: List<Pair<Int, Int>>) {
    /**
     * The pixels the stamp covers around [x] and [y] with cells [scale] pixels wide. Any past an edge
     * come back in at the opposite one.
     */
    fun spots(x: Int, y: Int, scale: Int): List<Pair<Int, Int>> {
        val left = x - width * scale / 2
        val top = y - height * scale / 2
        return cells.flatMap { (column, row) ->
            (0 until scale * scale).map { dot ->
                (left + column * scale + dot % scale).mod(SIDE) to (top + row * scale + dot / scale).mod(SIDE)
            }
        }
    }
}

val STAMP_SCALES: List<Int> = listOf(1, 2)

/**
 * The stamps to choose from, pictures first and plain shapes after them.
 */
val patternStamps: List<PatternStamp> by lazy { pictures.map(::picture) + plainShapes }

private fun picture(rows: String): PatternStamp {
    val lines = rows.trimIndent().lines()
    val cells = lines.flatMapIndexed { y, line -> line.indices.filter { line[it] == '#' }.map { it to y } }
    return PatternStamp(lines.maxOf { it.length }, lines.size, cells)
}

private fun plain(isShape: (x: Int, y: Int) -> Boolean): PatternStamp = PatternStamp(
    width = PLAIN_SIDE,
    height = PLAIN_SIDE,
    cells = (0 until PLAIN_SIDE * PLAIN_SIDE).map { it % PLAIN_SIDE to it / PLAIN_SIDE }.filter { (x, y) -> isShape(x, y) }
)

private fun around(isShape: (across: Float, down: Float) -> Boolean): PatternStamp =
    plain { x, y -> isShape(abs(x - MIDDLE), abs(y - MIDDLE)) }

private val plainShapes: List<PatternStamp> = listOf(
    around { across, down -> hypot(across, down) < 5.8f },
    around { across, down -> hypot(across, down).let { it > 3.6f && it < 6.2f } },
    around { across, down -> maxOf(across, down) < 5 },
    around { across, down -> across + down < 6.5f },
    plain { x, y -> y in 2..13 && abs(x - MIDDLE) <= (y - 1) / 2f },
    around { across, down -> minOf(across, down) < 2 && maxOf(across, down) < 6 },
    around { across, down -> abs(across - down) < 1.5f && maxOf(across, down) < 6 },
    around { across, down -> across < 6 && down < 6 && across + down / 2 < 7 },
    plain { x, y -> (x + y) % 8 < 3 },
    plain { x, y -> x / 8 == y / 8 },
    plain { x, y -> (y + (1.5 * sin(x / 8f * PI)).roundToInt()).mod(8) < 3 },
    plain { x, y -> y % 8 < 7 && (x + if (y < 8) 0 else 8) % 16 < 15 }
)

private val pictures = listOf(
    """
    ..##...##..
    .####.####.
    ###########
    ###########
    ###########
    .#########.
    ..#######..
    ...#####...
    ....###....
    .....#.....
    """,
    """
    .....#.....
    ....###....
    ....###....
    ###########
    .#########.
    ..#######..
    ..#######..
    .#########.
    .###...###.
    .#.......#.
    """,
    """
    ...####....
    .####......
    .###.......
    ###........
    ###........
    ###........
    ####.....#.
    .#########.
    .########..
    ...####....
    """,
    """
    .....####
    ....####.
    ...####..
    ..####...
    .########
    .....###.
    ....###..
    ...###...
    ..##.....
    .#.......
    """,
    """
    ....#....
    ....#....
    ...###...
    ..#####..
    ..#####..
    .#######.
    .##.####.
    .##.####.
    ..#####..
    ...###...
    """,
    """
    .....#....
    ....##....
    ....###...
    .#.####...
    .######.#.
    .########.
    ####.#####
    ###...####
    .##...###.
    ..##.###..
    """,
    """
    ........##
    ....#####.
    ..#######.
    .####.###.
    .###.####.
    ###.#####.
    ##.#####..
    #.#####...
    .####.....
    #.........
    """,
    """
    ...###...
    ...###...
    .##.#.##.
    ####.####
    ###...###
    ####.####
    .##.#.##.
    ...###...
    ...###...
    """,
    """
    #....#....#
    ##..###..##
    ###.###.###
    ###########
    ###########
    ###.###.###
    ###########
    ...........
    ###########
    """,
    """
    .........##
    ........###
    .......###.
    ......###..
    .....###...
    .#..###....
    .#####.....
    ..###......
    .####......
    ##..##.....
    #..........
    """,
    """
    ####.####
    #########
    ####.####
    ####.####
    #.......#
    ####.####
    ####.####
    .###.###.
    ..##.##..
    ....#....
    """,
    """
    .###.......
    ##.##......
    #...#......
    #...#######
    #...#######
    ##.##..#.##
    .###.....##
    """,
    """
    ..#####..
    .#######.
    #########
    #..###..#
    #..###..#
    #########
    .###.###.
    ..#####..
    ..#.#.#..
    ..#.#.#..
    """,
    """
    ...##.##...
    ...##.##...
    .#.##.##.#.
    ###.....###
    ##..###..##
    ...#####...
    ..#######..
    ..#######..
    ...##.##...
    """,
    """
    ....#####
    ....#####
    ....#...#
    ....#...#
    ....#...#
    ....#...#
    .####.###
    #####.###
    #####.##.
    .###.....
    """,
    """
    ..#######..
    .#..#.#..#.
    #...#.#...#
    ###########
    .#..#.#..#.
    ..#.#.#.#..
    ...#.#.#...
    ....###....
    .....#.....
    """
)
