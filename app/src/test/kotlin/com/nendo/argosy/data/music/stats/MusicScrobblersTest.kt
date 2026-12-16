package com.nendo.argosy.data.music.stats

import com.nendo.argosy.data.music.jellyfin.JellyfinScrobbler
import com.nendo.argosy.data.music.navidrome.NavidromeScrobbler
import com.nendo.argosy.domain.model.MusicSourceKind
import com.nendo.argosy.domain.model.MusicTrackIdentity
import io.mockk.every
import io.mockk.mockk
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test

class MusicScrobblersTest {

    private val navidrome = mockk<NavidromeScrobbler> { every { source } returns MusicSourceKind.NAVIDROME }
    private val jellyfin = mockk<JellyfinScrobbler> { every { source } returns MusicSourceKind.JELLYFIN }
    private val scrobblers = MusicScrobblers(navidrome, jellyfin)

    @Test
    fun `each server source reaches its own scrobbler`() {
        assertSame(navidrome, scrobblers.of(MusicSourceKind.NAVIDROME.token))
        assertSame(jellyfin, scrobblers.of(MusicSourceKind.JELLYFIN.token))
    }

    @Test
    fun `romm and device listens have no scrobbler`() {
        assertNull(scrobblers.of(MusicSourceKind.ROMM.token))
        assertNull(scrobblers.of(MusicTrackIdentity.SOURCE_LOCAL))
    }
}
