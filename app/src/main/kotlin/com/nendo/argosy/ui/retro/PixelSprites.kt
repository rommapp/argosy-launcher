package com.nendo.argosy.ui.retro

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope

/**
 * A small picture drawn letter by letter. `#` is the outline, `o` the body, `w` white, `a` the
 * accent, `y` gold and `r` the second accent. A dot is see-through.
 */
enum class PixelSprite(vararg val rows: String) {
    HOME(
        ".....##.....", "....#oo#....", "...#oooo#...", "..#oooooo#..", ".#oooooooo#.", "##oooooooo##",
        ".#oo####oo#.", ".#oo#ww#oo#.", ".#oo#ww#oo#.", ".#oo#ww#oo#.", ".##########.", "............"
    ),
    FRIENDS(
        "............", "..###.......", ".#ooo#.###..", ".#ooo##aaa#.", ".#ooo##aaa#.", "..###.#aaa#.",
        ".#ooo#.###..", "#ooooo#aaa#.", "#ooooo#aaaa#", "#ooooo#aaaa#", ".##########.", "............"
    ),
    PIN(
        "...######...", "..#oooooo#..", ".#oo####oo#.", ".#o#aaaa#o#.", ".#o#aaaa#o#.", ".#oo####oo#.",
        "..#oooooo#..", "...#oooo#...", "...#oooo#...", "....#oo#....", "....#oo#....", ".....##....."
    ),
    STACK(
        "..########..", "..#aaaaaa#..", ".##########.", ".#oooooooo#.", "############", "#oooooooooo#",
        "#oooooooooo#", "#ooo####ooo#", "#oooooooooo#", "#oooooooooo#", "############", "............"
    ),
    BOOKS(
        "............", ".###.###....", ".#a#.#o#.##.", ".#a#.#o##w#.", ".#a#.#o##w#.", ".#w#.#w##w#.",
        ".#a#.#o#.#w#", ".#a#.#o#.#w#", ".#a#.#o#.#w#", ".#a#.#o#..##", ".###.###....", "............"
    ),
    TV(
        "...#.....#..", "....#...#...", ".##########.", "#oooooooooo#", "#oaaaaaaooo#", "#oaaaaaao#o#",
        "#oaaaaaaooo#", "#oaaaaaao#o#", "#oooooooooo#", ".##########.", "..##....##..", "............"
    ),
    NOTE(
        ".....######.", "....#wwwww#.", "....#w###w#.", "....#w#.#w#.", "....#w#.#w#.", "....#w#.#w#.",
        "..###w###w#.", ".#aaw##aaw#.", ".#aaa##aaa#.", ".#aaa##aaa#.", "..###..###..", "............"
    ),
    OPEN_BOOK(
        "............", ".####..####.", "#wwww##wwww#", "#w##w##w##w#", "#wwww##wwww#", "#w##w##w##w#",
        "#wwww##wwww#", "#w##w##w##w#", "#wwww##wwww#", "#aaaa##aaaa#", "############", "............"
    ),
    TRAY(
        "....####....", "....#oo#....", "....#oo#....", ".####oo####.", "..#oooooo#..", "...#oooo#...",
        "....#oo#....", "##...##...##", "#a#......#a#", "#aa######aa#", "#aaaaaaaaaa#", "############"
    ),
    CYCLE(
        "...#####.##.", "..#ooooo#o#.", ".#oo###ooo#.", "#oo#..#ooo#.", "#o#...#####.", "............",
        ".#####...#a#", ".#aaa#..#aa#", ".#aaa###aa#.", ".#a#aaaaa#..", ".##.#####...", "............"
    ),
    FLOPPY(
        "###########.", "#o#aaaa#oo##", "#o#aa#a#ooo#", "#o#aa#a#ooo#", "#o######ooo#", "#oooooooooo#",
        "#o########o#", "#o#wwwwww#o#", "#o#w####w#o#", "#o#wwwwww#o#", "#o#wwwwww#o#", "############"
    ),
    APPS(
        "............", ".###.##.###.", ".#o#.##.#o#.", ".###.##.###.", "............", ".###.##.###.",
        ".#a#.##.#a#.", ".###.##.###.", "............", ".###.##.###.", ".#o#.##.#o#.", ".###.##.###."
    ),
    RESUME(
        "............", "############", "#oooooooooo#", "#oo##oooooo#", "#oo#a##oooo#", "#oo#aaa##oo#",
        "#oo#aaa##oo#", "#oo#a##oooo#", "#oo##oooooo#", "#oooooooooo#", "############", "............"
    ),
    GEAR(
        "....####....", ".##.#oo#.##.", "#oo##oo##oo#", "#oooooooooo#", ".#oo####oo#.", "##o#....#o##",
        "##o#....#o##", ".#oo####oo#.", "#oooooooooo#", "#oo##oo##oo#", ".##.#oo#.##.", "....####...."
    ),
    PAD(
        "................", "..####....####..", ".#oooo####oooo#.", "#oo#ooooooooaoo#", "#o###oo#o#oaoao#",
        "#oo#ooooooooaoo#", "#oooo######oooo#", ".#oo#......#oo#.", "..##........##.."
    ),
    HAND(
        "....####....", ".####ww#....", "#wwwwww#####", "#wwwwwwwwww#", ".##wwwwwwww#", "#wwwwwwww##.",
        ".##wwwwww#..", "#wwwwwww#...", ".#######...."
    ),
    CUP(
        "###########", "#a#yyyyy#a#", "#a#yyywy#a#", ".##yyywy##.", "..#yyyyy#..", "...#yyy#...", "....#y#....",
        "...#yyy#...", "...#####..."
    ),
    SHIP(
        ".......#........", "......###.......", "......#ww#......", ".....#wwww#.....", ".....#wwwww#....",
        "....#wrrwwww#...", "....#wrrwwww#...", ".......##.......", "#######oo######.", "#oooooooooooooo#",
        ".#oaoaoaoaoaoo#.", "..############.."
    );

    val height: Int get() = rows.size
}

/**
 * The colors one sprite is drawn in.
 */
data class SpriteInk(
    val body: Color = RetroColors.hint,
    val accent: Color,
    val second: Color = accent,
    val outline: Color = RetroColors.paperInk
)

fun DrawScope.pixelSprite(sprite: PixelSprite, x: Int, y: Int, ink: SpriteInk) {
    sprite.rows.forEachIndexed { row, line ->
        var column = 0
        while (column < line.length) {
            val mark = line[column]
            var end = column + 1
            while (end < line.length && line[end] == mark) end++
            inkOf(mark, ink)?.let { pixelRect(x + column, y + row, end - column, 1, it) }
            column = end
        }
    }
}

private fun inkOf(mark: Char, ink: SpriteInk): Color? = when (mark) {
    '#' -> ink.outline
    'o' -> ink.body
    'a' -> ink.accent
    'r' -> ink.second
    'w' -> RetroColors.white
    'y' -> RetroColors.signal
    else -> null
}

/**
 * A one-color mark, drawn with a shadow a pixel down and right.
 */
enum class PixelMark(vararg val rows: String) {
    LEFT("...#", "..##", ".###", "####", ".###", "..##", "...#"),
    RIGHT("#...", "##..", "###.", "####", "###.", "##..", "#..."),
    DOWNLOAD("..##..", "..##..", "..##..", "######", ".####.", "..##.."),
    STAR("...#...", "..###..", "#######", ".#####.", ".##.##.", "#.....#"),
    HEART(".##.##.", "#######", "#######", ".#####.", "..###..", "...#..."),
    CHECK("....#", "...##", "#.##.", "###..", ".#..."),
    PIN("#####", ".###.", ".###.", "#####", "..#..", "..#.."),
    CROSS("##...##", ".##.##.", "..###..", "...#...", "..###..", ".##.##.", "##...##"),
    CIRCLE("..###..", ".#...#.", "#.....#", "#.....#", "#.....#", ".#...#.", "..###.."),
    SQUARE("#######", "#.....#", "#.....#", "#.....#", "#.....#", "#.....#", "#######"),
    UP("...#...", "..###..", ".#####.", "#######"),
    DOWN("#######", ".#####.", "..###..", "...#..."),
    PLAY("#....", "##...", "###..", "####.", "#####", "####.", "###..", "##...", "#...."),
    PAUSE("###.###", "###.###", "###.###", "###.###", "###.###", "###.###", "###.###"),
    REWIND("...#..#", "..##.##", ".######", "#######", ".######", "..##.##", "...#..#"),
    FAST_FORWARD("#..#...", "##.##..", "######.", "#######", "######.", "##.##..", "#..#..."),
    MOON("..###..", ".##....", "##.....", "##.....", "##....#", ".##..##", "..####."),
    DOTS("##.##.##", "##.##.##"),
    SHUFFLE(
        ".......#...", "##.....##..", "..#..#####.", "...#.#.##..", "....#..#...", "...#.......",
        "....#..#...", "...#.#.##..", "..#..#####.", "##.....##..", ".......#..."
    ),
    LENS(
        "..####.....", ".#....#....", "#......#...", "#......#...", "#......#...", "#......#...",
        ".#....#....", "..#####....", "......###..", ".......###.", "........##."
    ),
    LEVELS(
        "........##", "........##", "....##..##", "....##..##", "....##..##",
        "##..##..##", "##..##..##", "##..##..##", "##..##..##", "##..##..##"
    ),
    FUNNEL(
        "###########", "#.........#", ".#.......#.", "..#.....#..", "...#...#...",
        "....#.#....", "....#.#....", "....#.#....", "....###...."
    ),
    TRIANGLE("...#...", "...#...", "..#.#..", "..#.#..", ".#...#.", ".#...#.", "#######");

    val width: Int get() = rows.first().length
}

fun DrawScope.pixelMark(mark: PixelMark, x: Int, y: Int, color: Color, shadow: Boolean = true) {
    if (shadow) markIn(mark, x + 1, y + 1, shadowUnder(color))
    markIn(mark, x, y, color)
}

private fun DrawScope.markIn(mark: PixelMark, x: Int, y: Int, color: Color) {
    mark.rows.forEachIndexed { row, line ->
        line.forEachIndexed { column, letter -> if (letter == '#') pixelRect(x + column, y + row, 1, 1, color) }
    }
}
