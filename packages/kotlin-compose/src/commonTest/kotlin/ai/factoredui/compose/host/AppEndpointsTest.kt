package ai.factoredui.compose.host

import kotlin.test.Test
import kotlin.test.assertEquals

class AppEndpointsTest {
    @Test
    fun no_base_means_spec_and_action_beside_the_page() {
        assertEquals(AppEndpoints("spec", "action"), appEndpointsOf(null))
        assertEquals(AppEndpoints("spec", "action"), appEndpointsOf("  "))
    }

    @Test
    fun a_base_is_joined_with_one_slash_whether_or_not_it_ends_in_one() {
        assertEquals(AppEndpoints("https://app.example/api/spec", "https://app.example/api/action"), appEndpointsOf("https://app.example/api/"))
        assertEquals(AppEndpoints("/api/spec", "/api/action"), appEndpointsOf("/api"))
        assertEquals(AppEndpoints("/spec", "/action"), appEndpointsOf("/"))
    }

    @Test
    fun the_action_body_names_the_action_and_carries_its_params_as_json() {
        val body = actionRequestBody("choose", mapOf("id" to "b", "amount" to 2.5, "tags" to listOf("x", null), "nested" to mapOf("on" to true)))
        assertEquals("""{"action":"choose","params":{"id":"b","amount":2.5,"tags":["x",null],"nested":{"on":true}}}""", body)
    }
}
