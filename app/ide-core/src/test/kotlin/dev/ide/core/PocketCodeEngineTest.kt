package dev.ide.core

import dev.ide.lang.highlight.UsageAccess
import dev.ide.testkit.withTempDir
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** Exercise the language services used by the phone sheet with no network or model profile. */
class PocketCodeEngineTest {
    @Test fun kotlinLocalIsDistinctFromAnotherFunctionAndNonCode() {
        checkFile("Cart.kt", "variable", """
            package com.example.core
            fun price(): Int {
                val amount = 2
                val label = "amount"
                return amount // amount
            }
            fun separate(): Int { val amount = 7; return amount }
        """.trimIndent())
    }

    @Test fun javaLocalIsDistinctFromAnotherMethodAndNonCode() {
        checkFile("Cart.java", "local variable", """
            package com.example.core;
            class Cart {
                int price() {
                    int amount = 2;
                    String label = "amount";
                    return amount; // amount
                }
                int separate() { int amount = 7; return amount; }
            }
        """.trimIndent())
    }

    private fun checkFile(name: String, label: String, text: String) {
        withTempDir("pocket-code") { root ->
            IdeServices.bootstrapJavaDemo(root).use { ide ->
                val dir = ide.sourceRoots(ide.modules().first { it.name == "core" }).first()
                val file = dir.resolve("com/example/core").resolve(name)
                ide.save(file, text)
                val declaration = text.indexOf("amount")
                val reference = text.indexOf("return amount") + "return ".length
                val target = assertNotNull(ide.prepareRename(file, text, declaration))
                assertEquals("amount" to label, target.oldName to target.kind)
                val expected = listOf(declaration, reference)
                for (at in expected) {
                    val hits = assertNotNull(ide.usageHighlights(file, text, at)).sortedBy { it.range.start }
                    assertEquals(expected, hits.map { it.range.start })
                    assertEquals(UsageAccess.DECLARATION, hits.first().access)
                    assertEquals(UsageAccess.READ, hits.last().access)
                    assertTrue(hits.all { text.substring(it.range.start, it.range.end) == "amount" })
                }
                val live = text.replace("price()", "subtotal()")
                assertTrue(ide.fileStructure(file, live).any { it.nameOffset == live.indexOf("subtotal") })
                assertEquals(text, Files.readString(file))
            }
        }
    }
}
