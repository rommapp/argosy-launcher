package com.nendo.argosy

import org.junit.Assert.assertEquals
import org.junit.Test

class ArgosyActivityNewIntentTest {

    @Test
    fun `a started launcher opens the link itself`() {
        assertEquals(NewIntentRoute.LINK_HERE, newIntentRoute(hasLink = true, launcherStarted = true))
    }

    @Test
    fun `an activity that gave up its display passes the link to the launcher already running`() {
        assertEquals(NewIntentRoute.LINK_TO_RUNNING_LAUNCHER, newIntentRoute(hasLink = true, launcherStarted = false))
    }

    @Test
    fun `without a link a started launcher treats the intent as a Home press`() {
        assertEquals(NewIntentRoute.HOME, newIntentRoute(hasLink = false, launcherStarted = true))
    }

    @Test
    fun `without a link an activity that gave up its display does nothing`() {
        assertEquals(NewIntentRoute.IGNORE, newIntentRoute(hasLink = false, launcherStarted = false))
    }
}
