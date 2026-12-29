package com.nendo.argosy.domain.model

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeSectionsTest {

    private val recent = HomeSectionKey.theme(HomeColumnTheme.CONTINUE)
    private val favorites = HomeSectionKey.theme(HomeColumnTheme.FAVORITES)
    private val snes = HomeSectionKey.platform("snes", "snes")
    private val gba = HomeSectionKey.platform("gba", null)
    private val psx = HomeSectionKey.platform("psx", "ps1")
    private val playing = HomeSectionKey("collection:1")
    private val backlog = HomeSectionKey("collection:2")
    private val nextUp = HomeSectionKey.media(HomeMediaColumnKind.NEXT_UP)

    private val offered = listOf(recent, favorites, snes, gba, playing, nextUp)
    private val everyPlatform = HomeSectionKey.everyOf(HomeSectionGroup.PLATFORM)

    @Test
    fun `without an order of its own Home keeps the layout's`() {
        assertEquals(offered, HomeSections().arrange(offered))
        assertEquals(offered.reversed(), HomeSections().arrange(offered.reversed()))
    }

    @Test
    fun `a collection can sit between platforms and ahead of everything`() {
        val sections = HomeSections(order = listOf(playing, recent, snes, backlog, gba))

        assertEquals(
            listOf(playing, recent, favorites, snes, backlog, gba, nextUp),
            sections.arrange(offered - nextUp + backlog + nextUp)
        )
    }

    @Test
    fun `a last section that turns up later lands at the end, whatever moved to the front`() {
        assertEquals(
            listOf(playing, recent, favorites, snes, gba, nextUp),
            HomeSections(order = listOf(playing, recent, favorites, snes, gba)).arrange(offered)
        )
    }

    @Test
    fun `a new platform lands after the last one and a new collection after the last collection`() {
        val sections = HomeSections().settled(offered)

        assertEquals(
            listOf(recent, favorites, snes, gba, psx, playing, backlog, nextUp),
            sections.arrange(listOf(recent, favorites, psx, snes, gba, backlog, playing, nextUp))
        )
    }

    @Test
    fun `a new platform stays hidden only while every other one is`() {
        val some = HomeSections(order = offered, hidden = setOf(snes))
        val all = HomeSections(order = offered, hidden = setOf(snes, gba))

        assertFalse(some.isHidden(psx))
        assertTrue(all.isHidden(psx))
    }

    @Test
    fun `a newly pinned collection shows even when the others are hidden`() {
        assertFalse(HomeSections(order = offered, hidden = setOf(playing)).isHidden(backlog))
    }

    @Test
    fun `hiding a whole kind covers sections not listed yet, and settling writes each one down`() {
        val sections = HomeSections(hidden = setOf(everyPlatform))
        assertEquals(listOf(recent, favorites, playing, nextUp), sections.shown(offered))

        val settled = sections.settled(offered)
        assertEquals(setOf(snes, gba), settled.hidden)
        assertEquals(sections.shown(offered), settled.shown(offered))
        assertTrue(settled.isHidden(psx))
    }

    @Test
    fun `settling keeps the place of a section that is away`() {
        val sections = HomeSections(order = listOf(snes, psx, gba, recent), hidden = setOf(psx))

        val settled = sections.settled(listOf(recent, snes, gba))

        assertEquals(listOf(snes, psx, gba, recent), settled.order)
        assertTrue(settled.isHidden(psx))
    }

    @Test
    fun `placing moves within a part, across to the other and back`() {
        val start = HomeSections().settled(offered)

        val first = start.placing(playing, shown = true, part = offered - playing, index = 0)
        assertEquals(listOf(playing, recent, favorites, snes, gba, nextUp), first.shown(offered))

        val hiddenOne = first.placing(snes, shown = false, part = emptyList(), index = 0)
        assertEquals(listOf(playing, recent, favorites, gba, nextUp), hiddenOne.shown(offered))

        val back = hiddenOne.placing(snes, shown = true, part = hiddenOne.shown(offered), index = 99)
        assertEquals(listOf(playing, recent, favorites, gba, nextUp, snes), back.shown(offered))
    }

    @Test
    fun `placing goes by what the player sees when a layout leaves sections out`() {
        val columnsOnly = HomeSectionKey.theme(HomeColumnTheme.GATHERING_DUST)
        val start = HomeSections().settled(listOf(recent, columnsOnly, favorites, snes))

        val moved = start.placing(snes, shown = true, part = listOf(recent, favorites), index = 1)

        assertEquals(listOf(recent, columnsOnly, snes, favorites), moved.order)
    }

    @Test
    fun `it reads back what it wrote`() {
        val sections = HomeSections(order = listOf(playing, snes, psx), hidden = setOf(psx, everyPlatform))

        assertEquals(sections, HomeSections.fromJson(JSONObject(sections.toJson().toString())))
        assertEquals(HomeSections(), HomeSections.fromJson(JSONObject()))
    }

    private fun hiddenIn(stored: String) = HomeLayoutSettings.fromJson(stored).sections.hidden

    private val picks = HomeSectionKey.theme(HomeColumnTheme.RECOMMENDATIONS)
    private val continueWatching = HomeSectionKey.media(HomeMediaColumnKind.CONTINUE_WATCHING)

    @Test
    fun `Home without stored sections keeps what the old row switches showed`() {
        assertEquals(setOf(continueWatching), hiddenIn("{}"))
        assertEquals(setOf(continueWatching), hiddenIn("""{"rails":{}}"""))
        assertEquals(
            setOf(picks, nextUp, HomeSectionKey.everyOf(HomeSectionGroup.LIBRARY)),
            hiddenIn(
                """{"selected":"CAROUSEL","rails":{"showContinueWatching":true,"showNextUp":false,""" +
                    """"showLibraries":false,"showRecommendations":false}}"""
            )
        )
    }

    @Test
    fun `where Columns had a switch of its own the layout in use decides`() {
        val columns = """"columns":{"hiddenThemes":["CONTINUE","GATHERING_DUST","PINNED_COLLECTION","RETIRED"],""" +
            """"showPlatformColumns":false},"rails":{"showRecommendations":false}}"""
        val dust = HomeSectionKey.theme(HomeColumnTheme.GATHERING_DUST)

        assertEquals(
            setOf(recent, dust, everyPlatform, HomeSectionKey.everyOf(HomeSectionGroup.COLLECTION), continueWatching),
            hiddenIn("""{"selected":"COLUMNS",$columns""")
        )
        assertEquals(setOf(dust, picks, continueWatching), hiddenIn("""{"selected":"CAROUSEL",$columns"""))
    }

    @Test
    fun `stored sections win over the old switches`() {
        val settings = HomeLayoutSettings(sections = HomeSections(order = listOf(playing, recent), hidden = setOf(snes)))
        val stored = JSONObject(settings.toJson()).put("rails", JSONObject().put("showNextUp", false)).toString()

        assertEquals(settings.sections, HomeLayoutSettings.fromJson(stored).sections)
        assertFalse(JSONObject(settings.toJson()).has("rails"))
    }

    @Test
    fun `each layout offers only what it draws`() {
        val dust = HomeSectionKey.theme(HomeColumnTheme.GATHERING_DUST)
        val movies = HomeSectionKey.library("a1")

        assertEquals(listOf(true, false, false), listOf(HomeLayoutKind.COLUMNS, HomeLayoutKind.CAROUSEL, HomeLayoutKind.AUTO_GRID).map { it.draws(dust) })
        assertEquals(listOf(false, true, false), listOf(HomeLayoutKind.COLUMNS, HomeLayoutKind.CAROUSEL, HomeLayoutKind.AUTO_GRID).map { it.draws(movies) })
        assertEquals(listOf(true, true, false), listOf(HomeLayoutKind.COLUMNS, HomeLayoutKind.CAROUSEL, HomeLayoutKind.AUTO_GRID).map { it.draws(nextUp) })
        assertTrue(HomeLayoutKind.entries.all { it.draws(snes) && it.draws(playing) && it.draws(favorites) })
    }
}
