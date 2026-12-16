package com.nendo.argosy.data.storage

import com.nendo.argosy.data.storage.AndroidDataClaims.Claim
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AndroidDataClaimsTest {

    private val files = "/data/media/0/Android/data/com.github.stenzek.duckstation/files"
    private val cards = "$files/memcards"
    private val claims = AndroidDataClaims()

    @Test
    fun `a folder claim covers everything under it and nothing beside it`() {
        val claim = Claim(cards, isTree = true)
        claims.add(listOf(claim))

        assertEquals(claim, claims.covering(cards))
        assertEquals(claim, claims.covering("$cards/sub/Game_1.mcd"))
        assertNull(claims.covering("${cards}2/Game_1.mcd"))
        assertNull(claims.covering("$files/savestates/Game_1.sav"))
        assertNull(claims.covering(files))
    }

    @Test
    fun `a shallow claim covers direct children only`() {
        claims.add(listOf(Claim(cards, isTree = false)))

        assertTrue(claims.covering("$cards/Game_1.mcd") != null)
        assertNull(claims.covering("$cards/sub/Game_1.mcd"))
    }

    @Test
    fun `the deepest folder claim answers for a path two claims cover`() {
        val outer = Claim(files, isTree = true)
        val inner = Claim(cards, isTree = true)
        claims.add(listOf(outer, inner, Claim(cards, isTree = false)))

        assertEquals(inner, claims.covering("$cards/Game_1.mcd"))
    }

    @Test
    fun `a folder above a claim touches it and outer claims come first`() {
        val shallow = Claim(cards, isTree = false)
        val card = Claim("$cards/Game_1.mcd", isTree = true)
        claims.add(listOf(card, shallow))

        assertEquals(listOf(shallow, card), claims.touching(listOf(files)))
        assertTrue(claims.touching(listOf("$files/savestates")).isEmpty())
    }

    @Test
    fun `a removed claim covers nothing`() {
        val claim = Claim(cards, isTree = true)
        claims.add(listOf(claim))
        claims.remove(listOf(claim))

        assertNull(claims.covering(cards))
        assertTrue(claims.all().isEmpty())
    }
}
