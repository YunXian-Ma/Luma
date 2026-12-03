package com.luma.core.creation.prompt

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class PromptTemplateTest {
    @Test
    fun replacesPlaceholders() {
        val rendered = PromptTemplate.render(
            "Hello {{name}}, you have {{count}} messages.",
            mapOf("name" to "Ada", "count" to "3"),
        )

        assertEquals("Hello Ada, you have 3 messages.", rendered)
    }

    @Test
    fun missingValueThrows() {
        assertThrows(IllegalArgumentException::class.java) {
            PromptTemplate.render("Hello {{name}}.", emptyMap())
        }
    }

    @Test
    fun userValueContainingBracesIsNotExpandedAgain() {
        val rendered = PromptTemplate.render(
            "Limit: {{max_nodes}}.",
            mapOf("max_nodes" to "{{max_nodes}}"),
        )

        assertEquals("Limit: {{max_nodes}}.", rendered)
    }

    @Test
    fun placeholdersListsAllNames() {
        val names = PromptTemplate.placeholders("{{a}} and {{b}} and {{a}} again")

        assertEquals(setOf("a", "b"), names)
    }
}
