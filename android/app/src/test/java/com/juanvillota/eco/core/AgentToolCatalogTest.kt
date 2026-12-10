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
    fun promptDescribesSkillsAndCriticalTools() {
        val prompt = AgentToolCatalog.prompt()
        assertTrue(prompt.contains("SKILL billetera"))
        assertTrue(prompt.contains("wallet_open"))
        assertTrue(prompt.contains("SKILL billetes"))
        assertTrue(prompt.contains("inspect_money"))
        assertTrue(prompt.contains("SKILL camara"))
        assertTrue(prompt.contains("torch"))
    }
}
