package ai.factoredui.compose.renderer

import ai.factoredui.compose.crawl.driveScreen
import ai.factoredui.compose.schema.Spec
import ai.factoredui.compose.share.ShareHost
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals

private val LOADING_PAGE = Json.decodeFromString(
    Spec.serializer(),
    """
    {"spec_version":1,"renderer_min":1,
     "state":{"small":{"amount":0}},
     "share":[{"path":"small.amount","query":"amount","store":"amount-store","format":"number"}],
     "root":{"id":"page","type":"column","props":{"on_load":{"action":"recompute","params":{"amount":"{small.amount}"}}},"children":[
       {"id":"shown","type":"text","props":{"value":"amount {small.amount}"}}
     ]}}
    """.trimIndent(),
)

private class StoredOnly(private val store: Map<String, String>) : ShareHost {
    override fun readQuery(): Map<String, String> = emptyMap()
    override fun replaceQuery(query: Map<String, String>) = Unit
    override fun readStore(key: String): String? = store[key]
    override fun writeStore(key: String, value: String?) = Unit
}

class OnLoadTest {
    @Test
    fun a_node_with_on_load_dispatches_it_once_with_the_shared_values_the_page_was_reloaded_with() {
        driveScreen(LOADING_PAGE, shareHost = StoredOnly(mapOf("amount-store" to "-10"))).use { screen ->
            screen.tree()
            val loads = screen.intents().filter { it.action == "recompute" }
            assertEquals(1, loads.size, "${screen.intents()}")
            assertEquals(-10.0, (loads.single().params["amount"] as Number).toDouble())
        }
    }
}
