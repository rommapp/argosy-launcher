package com.nendo.argosy.data.wallpaper

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import androidx.core.content.res.ResourcesCompat
import com.nendo.argosy.R
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import kotlin.math.max
import kotlin.math.min

private const val MARGIN_LEFT = 68f
private const val MARGIN_RIGHT = 65f
private const val FOOT = 63f
private const val LOGO_WIDTH = 450f
private const val LOGO_HEIGHT = 215f
private const val TITLE_SIZE = 96f
private const val TITLE_MIN_SIZE = 60f
private const val TITLE_LINES = 2
private const val TITLE_LINE_HEIGHT = 1.04f
private const val TITLE_WIDTH_FRACTION = 0.36f
private const val SERIES_SIZE = 42f
private const val SERIES_GAP = 1.06f
private const val TIME_SIZE = 150f
private const val TIME_GAP = 70f
private const val FACT_SIZE = 46f
private const val LINE_CLEARANCE = 40f
private const val BADGE_SIZE = 70f
private const val BADGE_GAP = 18f
private const val BADGE_LIFT = 34f
private const val BADGE_NOTE_SIZE = 48f
private const val CAP_HEIGHT = 0.72f
private const val BOLD = 800
private const val MEDIUM = 600
private const val CORNER_REACH_X = 2f
private const val CORNER_REACH_Y = 2.2f
private const val CORNER_MAX_SHADE = 0.8f
private const val CLOCK_MAX_SHADE = 0.6f
private const val CLOCK_INK_LUMINANCE = 0.75f
private const val CLOCK_REACH = 1.8f
private const val WHITE_LUMINANCE = 1f
private const val SAMPLE_COLUMNS = 48
private const val SAMPLE_ROWS = 24

internal class InGameArt(
    val gameId: Long,
    val title: String,
    val art: Bitmap,
    val logo: Bitmap?,
    val layout: InGameLayout,
    val earnedBefore: Set<Long>
)

internal class InGameDetails(
    val time: String?,
    val fact: String?,
    val badges: List<Bitmap>,
    val badgeNote: String?
) {
    companion object {
        val none = InGameDetails(time = null, fact = null, badges = emptyList(), badgeNote = null)
    }
}

private class Block(val bounds: RectF?, val images: List<PlacedImage>, val texts: List<PlacedText>)

private class Source(val bitmap: Bitmap, val crop: Rect, val bounds: RectF)

class InGameComposer @Inject constructor(@ApplicationContext private val context: Context) {

    private val typeface by lazy { ResourcesCompat.getFont(context, R.font.hanken_grotesk) }

    internal fun compose(game: InGameArt, details: InGameDetails, shot: Bitmap?): LockScreenScene.InGame {
        val layout = game.layout
        val artSource = wholeScreen(game.art, layout)
        val shotSource = shot?.let { uncoveredPart(it, layout) }
        val detailBlock = placeDetails(details, layout)
        val logoBlock = game.logo?.let { placeLogo(it, layout) }
        val logoInk = game.logo?.let { LockScreenShading.averageLuminance(pixels(it, Rect(0, 0, it.width, it.height))) }
        val logoReads = logoBlock != null && logoInk != null &&
            listOfNotNull(artSource, shotSource).all { cornerShade(it, logoBlock, logoInk, layout).second }
        val titleBlock = if (logoReads) logoBlock!! else placeTitle(game.title, layout)
        val titleInk = if (logoReads) logoInk!! else WHITE_LUMINANCE

        fun layer(source: Source): Layer = Layer(
            source.bitmap,
            source.crop,
            source.bounds,
            listOfNotNull(
                clockShade(source, layout),
                cornerShade(source, titleBlock, titleInk, layout).first,
                cornerShade(source, detailBlock, WHITE_LUMINANCE, layout).first
            )
        )
        return LockScreenScene.InGame(
            InGamePicture(
                layout = layout,
                art = layer(artSource),
                shot = shotSource?.let(::layer),
                lineColor = LockScreenShading.tintOfStrongestHue(pixels(artSource, rightOfLine(layout), layout)),
                images = titleBlock.images + detailBlock.images,
                texts = titleBlock.texts + detailBlock.texts
            )
        )
    }

    private fun placeLogo(logo: Bitmap, layout: InGameLayout): Block {
        val scale = min(LOGO_WIDTH * layout.unit / logo.width, LOGO_HEIGHT * layout.unit / logo.height)
        val left = MARGIN_LEFT * layout.unit
        val bottom = layout.height - FOOT * layout.unit
        val bounds = RectF(left, bottom - logo.height * scale, left + logo.width * scale, bottom)
        return Block(bounds, listOf(PlacedImage(logo, bounds)), emptyList())
    }

    private fun placeTitle(title: String, layout: InGameLayout): Block {
        val unit = layout.unit
        val split = LockScreenText.splitTitle(title)
        val maxWidth = layout.width * TITLE_WIDTH_FRACTION
        val paint = ink(TITLE_SIZE * unit, BOLD)
        var lines = LockScreenText.wrap(split.name, maxWidth, paint::measureText)
        while (paint.textSize > TITLE_MIN_SIZE * unit && !fits(lines, maxWidth, paint)) {
            paint.textSize = max(TITLE_MIN_SIZE * unit, paint.textSize * 0.94f)
            lines = LockScreenText.wrap(split.name, maxWidth, paint::measureText)
        }
        if (lines.size > TITLE_LINES) {
            lines = lines.take(TITLE_LINES - 1) + lines.drop(TITLE_LINES - 1).joinToString(" ")
        }
        lines = lines.map { LockScreenText.clip(it, maxWidth, paint::measureText) }

        val left = MARGIN_LEFT * unit
        val foot = layout.height - FOOT * unit
        val lineHeight = paint.textSize * TITLE_LINE_HEIGHT
        val texts = lines.mapIndexed { index, line ->
            PlacedText(line, left, foot - (lines.lastIndex - index) * lineHeight, paint)
        }.toMutableList()
        var top = foot - lines.lastIndex * lineHeight - paint.textSize * CAP_HEIGHT
        split.series?.let { series ->
            val seriesPaint = ink(SERIES_SIZE * unit, MEDIUM)
            val baseline = foot - lines.lastIndex * lineHeight - paint.textSize * SERIES_GAP
            texts += PlacedText(LockScreenText.clip(series, maxWidth, seriesPaint::measureText), left, baseline, seriesPaint)
            top = baseline - seriesPaint.textSize
        }
        val right = left + texts.maxOf { it.paint.measureText(it.text) }
        return Block(RectF(left, top, right, foot), emptyList(), texts)
    }

    private fun fits(lines: List<String>, maxWidth: Float, paint: Paint): Boolean =
        lines.size <= TITLE_LINES && lines.all { paint.measureText(it) <= maxWidth }

    private fun placeDetails(details: InGameDetails, layout: InGameLayout): Block {
        val unit = layout.unit
        val right = layout.width - MARGIN_RIGHT * unit
        val maxWidth = right - layout.rest - LINE_CLEARANCE * unit
        val texts = mutableListOf<PlacedText>()
        val images = mutableListOf<PlacedImage>()
        var baseline = layout.height - FOOT * unit
        var top = baseline
        var left = right

        fun place(text: String, paint: Paint) {
            texts += PlacedText(text, right, baseline, paint)
            left = min(left, right - paint.measureText(text))
            top = baseline - paint.textSize * CAP_HEIGHT
        }

        details.fact?.let { fact ->
            val paint = ink(FACT_SIZE * unit, MEDIUM, Paint.Align.RIGHT)
            place(LockScreenText.clip(fact, maxWidth, paint::measureText), paint)
            baseline -= TIME_GAP * unit
        }
        details.time?.let { time ->
            val paint = ink(TIME_SIZE * unit, BOLD, Paint.Align.RIGHT)
            val width = paint.measureText(time)
            if (width > maxWidth) paint.textSize *= maxWidth / width
            place(time, paint)
        }
        if (details.badges.isNotEmpty() || details.badgeNote != null) {
            val size = BADGE_SIZE * unit
            val bottom = top - BADGE_LIFT * unit
            var edge = right
            details.badgeNote?.let { note ->
                val paint = ink(BADGE_NOTE_SIZE * unit, MEDIUM, Paint.Align.RIGHT)
                val middle = bottom - size / 2 + paint.textSize * CAP_HEIGHT / 2
                texts += PlacedText(note, right, middle, paint)
                edge -= paint.measureText(note) + BADGE_GAP * unit
            }
            for (badge in details.badges.reversed()) {
                images += PlacedImage(badge, RectF(edge - size, bottom - size, edge, bottom))
                edge -= size + BADGE_GAP * unit
            }
            left = min(left, edge)
            top = bottom - size
        }
        val bounds = RectF(left, top, right, layout.height - FOOT * unit).takeIf { texts.isNotEmpty() || images.isNotEmpty() }
        return Block(bounds, images, texts)
    }

    private fun ink(size: Float, weight: Int, align: Paint.Align = Paint.Align.LEFT): Paint =
        Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
            color = WHITE
            textSize = size
            textAlign = align
            typeface = this@InGameComposer.typeface
            fontVariationSettings = "'wght' $weight"
        }

    private fun cornerShade(source: Source, block: Block, ink: Float, layout: InGameLayout): Pair<Shade?, Boolean> {
        val bounds = block.bounds ?: return null to true
        val onLeft = bounds.centerX() < layout.width / 2f
        val reach = if (onLeft) bounds.right else layout.width - bounds.left
        return shade(
            source, bounds, ink, CORNER_MAX_SHADE, layout,
            Shade(
                centerX = if (onLeft) 0f else layout.width.toFloat(),
                centerY = layout.height.toFloat(),
                radiusX = reach * CORNER_REACH_X,
                radiusY = (layout.height - bounds.top) * CORNER_REACH_Y,
                alpha = 1f
            )
        )
    }

    private fun clockShade(source: Source, layout: InGameLayout): Shade? {
        val half = LockScreenClock.halfWidth(layout.width, layout.height)
        val centerX = layout.width / 2f
        val bounds = RectF(
            centerX - half,
            layout.height * LockScreenClock.TOP,
            centerX + half,
            layout.height * LockScreenClock.BOTTOM
        )
        return shade(
            source, bounds, CLOCK_INK_LUMINANCE, CLOCK_MAX_SHADE, layout,
            Shade(centerX, bounds.centerY(), half * CLOCK_REACH, bounds.height() / 2 * CLOCK_REACH, alpha = 1f),
            LARGE_TEXT_CONTRAST
        ).first
    }

    private fun shade(
        source: Source,
        behind: RectF,
        ink: Float,
        maxAlpha: Float,
        layout: InGameLayout,
        full: Shade,
        minContrast: Float = READABLE_CONTRAST
    ): Pair<Shade?, Boolean> {
        val colors = pixels(source, behind, layout)
        val strength = FloatArray(colors.size) { index ->
            val x = behind.left + (index % SAMPLE_COLUMNS + 0.5f) / SAMPLE_COLUMNS * behind.width()
            val y = behind.top + (index / SAMPLE_COLUMNS + 0.5f) / SAMPLE_ROWS * behind.height()
            full.strengthAt(x, y)
        }
        val need = LockScreenShading.weakestReadable(ink, Backdrop(colors, strength), maxAlpha, minContrast)
        return full.copy(alpha = need.alpha).takeIf { need.alpha > 0f } to need.readable
    }

    private fun rightOfLine(layout: InGameLayout): RectF =
        RectF(layout.rest, 0f, layout.width.toFloat(), layout.height.toFloat())

    private fun wholeScreen(bitmap: Bitmap, layout: InGameLayout): Source {
        val bounds = RectF(0f, 0f, layout.width.toFloat(), layout.height.toFloat())
        return Source(bitmap, LockScreenArtRenderer.centerCrop(bitmap, bounds.width() / bounds.height()), bounds)
    }

    private fun uncoveredPart(shot: Bitmap, layout: InGameLayout): Source {
        val natural = layout.height * shot.width.toFloat() / shot.height
        val width = natural.coerceIn(min(layout.uncoveredWidth, layout.width.toFloat()), layout.width.toFloat())
        val bounds = RectF(0f, 0f, width, layout.height.toFloat())
        return Source(shot, LockScreenArtRenderer.centerCrop(shot, bounds.width() / bounds.height()), bounds)
    }

    private fun pixels(source: Source, area: RectF, layout: InGameLayout): IntArray {
        val sampled = Bitmap.createBitmap(SAMPLE_COLUMNS, SAMPLE_ROWS, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(sampled)
        canvas.scale(SAMPLE_COLUMNS / area.width(), SAMPLE_ROWS / area.height())
        canvas.translate(-area.left, -area.top)
        canvas.clipRect(0f, 0f, layout.width.toFloat(), layout.height.toFloat())
        canvas.drawBitmap(source.bitmap, source.crop, source.bounds, Paint(Paint.FILTER_BITMAP_FLAG))
        return read(sampled)
    }

    private fun pixels(bitmap: Bitmap, area: Rect): IntArray {
        val sampled = Bitmap.createBitmap(SAMPLE_COLUMNS, SAMPLE_ROWS, Bitmap.Config.ARGB_8888)
        Canvas(sampled).drawBitmap(bitmap, area, Rect(0, 0, SAMPLE_COLUMNS, SAMPLE_ROWS), Paint(Paint.FILTER_BITMAP_FLAG))
        return read(sampled)
    }

    private fun read(sampled: Bitmap): IntArray {
        val colors = IntArray(sampled.width * sampled.height)
        sampled.getPixels(colors, 0, sampled.width, 0, 0, sampled.width, sampled.height)
        sampled.recycle()
        return colors
    }
}
