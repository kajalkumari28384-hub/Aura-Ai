package com.aura.ai.agent

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LocalPlannerTest {

    private val planner = LocalPlanner()

    @Test
    fun `stop words map to stop action`() {
        listOf("stop", "Ruko", "bas karo", "cancel", "band karo", "रुको").forEach { word ->
            val plan = planner.plan(word)
            assertNotNull("no plan for: $word", plan)
            assertTrue(plan!!.actions.first() is AgentAction.Stop)
        }
    }

    @Test
    fun `launch app in three languages`() {
        assertEquals(
            "youtube",
            (planner.plan("open youtube")!!.actions.first() as AgentAction.LaunchApp).query,
        )
        assertEquals(
            "whatsapp",
            (planner.plan("whatsapp kholo")!!.actions.first() as AgentAction.LaunchApp).query,
        )
        assertEquals(
            "instagram",
            (planner.plan("instagram खोलो")!!.actions.first() as AgentAction.LaunchApp).query,
        )
    }

    @Test
    fun `volume commands`() {
        assertTrue(planner.plan("volume up")!!.actions.first() is AgentAction.Volume)
        assertTrue(planner.plan("आवाज़ बढ़ाओ")!!.actions.first() is AgentAction.Volume)
        assertTrue(planner.plan("mute")!!.actions.first() is AgentAction.Volume)
        val set = planner.plan("volume set 40")!!.actions.first() as AgentAction.Volume
        assertEquals(40, set.level)
    }

    @Test
    fun `read screen commands`() {
        assertTrue(planner.plan("read screen")!!.actions.first() is AgentAction.ReadScreen)
        assertTrue(planner.plan("screen padho")!!.actions.first() is AgentAction.ReadScreen)
        assertTrue(planner.plan("स्क्रीन पढ़ो")!!.actions.first() is AgentAction.ReadScreen)
    }

    @Test
    fun `scroll commands`() {
        assertEquals("down", (planner.plan("scroll down")!!.actions.first() as AgentAction.Scroll).direction)
        assertEquals("up", (planner.plan("नीचे स्क्रॉल")!!.actions.first() as AgentAction.Scroll).direction)
    }

    @Test
    fun `youtube search patterns`() {
        val plan = planner.plan("YouTube pe shape of you bajao")
        assertNotNull(plan)
        val action = plan!!.actions.first()
        assertTrue(action is AgentAction.SearchYouTube)
        assertTrue((action as AgentAction.SearchYouTube).query.contains("shape of you"))

        val plan2 = planner.plan("search youtube for never gonna give you up")
        assertTrue(plan2!!.actions.first() is AgentAction.SearchYouTube)
    }

    @Test
    fun `settings routing`() {
        assertEquals(
            "wifi",
            (planner.plan("wifi settings kholo")!!.actions.first() as AgentAction.OpenSettings).target,
        )
        assertEquals(
            "app",
            (planner.plan("open settings")!!.actions.first() as AgentAction.OpenSettings).target,
        )
    }

    @Test
    fun `back and home`() {
        assertTrue(planner.plan("go back")!!.actions.first() is AgentAction.Global)
        assertEquals(
            "home",
            (planner.plan("go home")!!.actions.first() as AgentAction.Global).action,
        )
    }

    @Test
    fun `download url extraction keeps case`() {
        val url = "https://Example.com/Pic.JPG"
        val plan = planner.plan("download $url")
        assertNotNull(plan)
        val action = plan!!.actions.first() as AgentAction.DownloadFile
        assertEquals(url, action.url)
    }

    @Test
    fun `brightness percent maps to 0-255`() {
        val action = planner.plan("brightness 50")!!.actions.first() as AgentAction.SetBrightness
        assertEquals(127, action.level)
    }

    @Test
    fun `unknown instruction returns null for ai fallback`() {
        assertNull(planner.plan("mere liye ek kavita likho jismein Chand ho"))
    }

    @Test
    fun `offline help mentions local commands`() {
        val help = LocalPlanner.offlineHelp()
        assertTrue(help.contains("YouTube"))
        assertTrue(help.contains("API key"))
    }
}
