package com.juanvillota.eco.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AgentToolCatalogTest {

    @Test
    fun everyToolIsReachableFromASkill() {
        val flat = AgentToolCatalog.all.map { it.name }.toSet()
        val grouped = AgentToolCatalog.skills
            .flatMap { skill -> skill.tools }
            .map { tool -> tool.name }
            .toSet()
        assertEquals(flat, grouped)
    }

    @Test
    fun catalogHasTheNewAccessibilityAndOnlineTools() {
        val names = AgentToolCatalog.all.map { it.name }.toSet()
        assertTrue("repeat_last" in names)
        assertTrue("volume_control" in names)
        assertTrue("battery_status" in names)
        assertTrue("weather" in names)
        assertTrue("news" in names)
        assertTrue("expense_list" in names)
        assertTrue("camera" !in names)
        assertTrue("camera_settings" !in names)
        assertTrue("respond" !in names)
    }
}
