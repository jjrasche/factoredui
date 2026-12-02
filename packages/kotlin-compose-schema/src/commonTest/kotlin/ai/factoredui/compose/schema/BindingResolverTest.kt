package ai.factoredui.compose.schema

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class BindingResolverTest {

    private val context = mapOf<String, Any?>(
        "shell" to mapOf("inputText" to "hello", "hasResult" to true),
        "user" to mapOf("name" to "Alice"),
        "count" to 42,
        "flag" to false,
    )

    @Test
    fun isBindingRefDetectsCorrectFormat() {
        assertTrue(BindingResolver.isBindingRef("{shell.inputText}"))
        assertFalse(BindingResolver.isBindingRef("plain string"))
        assertFalse(BindingResolver.isBindingRef("{unclosed"))
        assertFalse(BindingResolver.isBindingRef("no{braces}here wrapped"))
    }

    @Test
    fun resolveBindingWalksNestedPath() {
        assertEquals("hello", BindingResolver.resolveBinding("{shell.inputText}", context))
        assertEquals("Alice", BindingResolver.resolveBinding("{user.name}", context))
    }

    @Test
    fun aKeyWithAHyphenSuchAsAMonthResolves() {
        val months = mapOf<String, Any?>("row" to mapOf("values" to mapOf("2026-12" to -5.0)))
        assertEquals(-5.0, BindingResolver.resolveBinding("{row.values.2026-12}", months))
    }

    @Test
    fun resolveBindingReturnsTrueBoolean() {
        assertEquals(true, BindingResolver.resolveBinding("{shell.hasResult}", context))
    }

    @Test
    fun resolveBindingReturnsNullForMissingPath() {
        assertNull(BindingResolver.resolveBinding("{missing.path}", context))
    }

    @Test
    fun resolveTextInterpolatesInlineBindings() {
        val result = BindingResolver.resolveText("Hello {user.name}!", context)
        assertEquals("Hello Alice!", result)
    }

    @Test
    fun resolveTextShowsAWholeNumberWithoutATrailingPointZero() {
        val ctx = mapOf<String, Any?>("n" to 13.0, "area" to 625.0, "ratio" to 0.5, "count" to 3)
        assertEquals("13 x 625 sq ft, 0.5, 3", BindingResolver.resolveText("{n} x {area} sq ft, {ratio}, {count}", ctx))
    }

    @Test
    fun resolveBindingIndexesIntoListByNumericSegment() {
        val ctx = mapOf<String, Any?>(
            "items" to listOf(
                mapOf("name" to "first"),
                mapOf("name" to "second"),
            ),
        )
        assertEquals("first", BindingResolver.resolveBinding("{items.0.name}", ctx))
        assertEquals("second", BindingResolver.resolveBinding("{items.1.name}", ctx))
    }

    @Test
    fun resolveBindingReturnsNullForOutOfRangeIndex() {
        val ctx = mapOf<String, Any?>("items" to listOf("a", "b"))
        assertNull(BindingResolver.resolveBinding("{items.5}", ctx))
    }

    @Test
    fun isVisibleReturnsTrueWhenNoRef() {
        assertTrue(BindingResolver.isVisible(null, context))
    }

    @Test
    fun isVisibleResolvesToFalseForFalseyBinding() {
        assertFalse(BindingResolver.isVisible("{flag}", context))
    }

    @Test
    fun isVisibleResolvesToTrueForTruthyBinding() {
        assertTrue(BindingResolver.isVisible("{shell.hasResult}", context))
    }

    @Test
    fun isVisibleComparesTheBoundValueToALiteralAfterAnEqualsSign() {
        assertTrue(BindingResolver.isVisible("{count}=42", context))
        assertTrue(BindingResolver.isVisible("{count}=42.0", context))
        assertFalse(BindingResolver.isVisible("{count}=7", context))
        assertTrue(BindingResolver.isVisible("{user.name}=Alice", context))
        assertFalse(BindingResolver.isVisible("{nothing.here}=0", context))
    }
}
