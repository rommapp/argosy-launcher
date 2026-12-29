package com.nendo.argosy.libretro

import android.view.InputDevice
import com.nendo.argosy.core.input.GrabbedPad
import com.nendo.argosy.core.input.VirtualPadStatus
import com.nendo.argosy.core.input.VirtualPads
import com.nendo.argosy.core.input.currentSeatPads
import com.nendo.argosy.core.input.hardwareIdOf
import com.nendo.argosy.core.input.pads.FakePads
import com.nendo.argosy.data.local.entity.ControllerOrderEntity
import com.nendo.argosy.hardware.vpad.VirtualPadLayout
import com.nendo.argosy.hardware.vpad.VpadMode
import com.nendo.argosy.hardware.vpad.VpadState
import io.mockk.every
import io.mockk.mockkObject
import io.mockk.unmockkObject
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class UntakenPadPortsTest {

    private val pads = FakePads()
    private val numbered = pads.pad(deviceId = 20, vendorId = 0x0079, productId = 0x0006, name = "USB Gamepad", descriptor = "usb")
    private val twin = pads.pad(deviceId = 21, vendorId = 0x0079, productId = 0x0006, name = "USB Gamepad", descriptor = "usb2")
    private val ordinary = pads.pad(deviceId = 22, descriptor = "xbox")
    private val argosy = (1..VirtualPadLayout.PAD_COUNT).map {
        pads.pad(deviceId = 30 + it, vendorId = VirtualPadLayout.VENDOR_ID, productId = it, name = "Argosy P$it")
    }
    private val status = MutableStateFlow(VirtualPadStatus())
    private val resolver = ControllerPortResolver()

    @Before
    fun setUp() {
        pads.install()
        pads.connect(numbered, twin, ordinary, *argosy.toTypedArray())
        mockkObject(VirtualPads)
        every { VirtualPads.status } returns status
        every { VirtualPads.running } answers { status.value.running }
        every { VirtualPads.physicalBehind(any()) } returns null
        gatekeeper()
    }

    @After
    fun tearDown() {
        unmockkObject(VirtualPads)
        pads.uninstall()
    }

    private fun gatekeeper(vararg players: Int) {
        status.value = VirtualPadStatus(
            VpadState.RUNNING,
            VpadMode.GATEKEEPER,
            players.map { GrabbedPad(it, 1, it, "d$it", "Pad $it", isBuiltIn = false) },
            untaken = setOf("usb", "usb2")
        )
    }

    private fun settle(): List<Pair<Int, Int?>> = buildList {
        resolver.settleUntaken(status.value) { deviceId -> add(deviceId to resolver.peekPort(InputDevice.getDevice(deviceId)!!)) }
    }

    @Test
    fun `a pad the daemon can't take plays on the lowest port no Pn holds`() {
        gatekeeper(1, 3)

        assertEquals(1, resolver.getPort(numbered))
        assertEquals(3, resolver.getPort(twin))
        assertEquals(listOf(0, 1, 2, 3), argosy.map(resolver::getPort))
    }

    @Test
    fun `a pad the daemon may still take gets none`() {
        assertEquals(ControllerPortResolver.NO_PORT, resolver.getPort(ordinary))
    }

    @Test
    fun `it makes way for a Pn that comes later, after its old port is let go`() {
        assertEquals(0, resolver.getPort(numbered))
        assertEquals(1, resolver.getPort(twin))

        gatekeeper(1)
        assertEquals(listOf<Pair<Int, Int?>>(20 to 0), settle())

        assertEquals(2, resolver.getPort(numbered))
        assertEquals(1, resolver.getPort(twin))
        assertTrue(settle().isEmpty())
    }

    @Test
    fun `with every port on a Pn it has none, and gets one back once a Pn leaves`() {
        gatekeeper(1, 2, 3, 4)
        assertEquals(ControllerPortResolver.NO_PORT, resolver.getPort(numbered))

        gatekeeper(1, 2, 4)
        assertEquals(2, resolver.getPort(numbered))
    }

    @Test
    fun `it keeps the seat Controller Order gave it while no Pn holds that`() {
        resolver.setControllerOrder(listOf(ControllerOrderEntity(2, hardwareIdOf(numbered), "USB Gamepad")))

        assertEquals(2, resolver.getPort(numbered))
    }

    @Test
    fun `taking player one tells the listeners, and the seat screen counts it`() {
        val claims = mutableListOf<Pair<String, Int>>()
        resolver.addPortClaimedListener { id, port -> claims += id to port }
        repeat(2) { resolver.getPort(numbered) }

        assertEquals(listOf(hardwareIdOf(numbered) to 0), claims)
        assertEquals(hardwareIdOf(numbered), resolver.playerOneControllerId())
        assertEquals(setOf(hardwareIdOf(numbered), hardwareIdOf(twin)), currentSeatPads().map { it.controllerId }.toSet())
    }

    @Test
    fun `the daemon's list is read from its status`() {
        val parsed = VirtualPads.parse(
            """{"state":"running","mode":"gatekeeper","pads":[],"untaken":["usb"]}""", "running"
        )

        assertTrue(parsed.leavesAlone("usb"))
        assertEquals(false, parsed.leavesAlone("xbox"))
    }
}
