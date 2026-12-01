package ai.factoredui.host

import ai.factoredui.compose.host.BrowserShareHost
import ai.factoredui.compose.host.SpecLoad
import ai.factoredui.compose.host.browserTheme
import ai.factoredui.compose.host.loadSpecFrom
import ai.factoredui.compose.host.pageEndpoints
import ai.factoredui.compose.host.serverActions
import ai.factoredui.compose.renderer.RenderContext
import ai.factoredui.compose.renderer.RenderSpec
import ai.factoredui.compose.renderer.applyActionAnswer
import ai.factoredui.compose.schema.Spec
import ai.factoredui.compose.schema.SpecNode
import ai.factoredui.compose.schema.SpecNodeType
import ai.factoredui.compose.schema.SpecValue
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.window.ComposeViewport
import kotlinx.coroutines.flow.MutableStateFlow
import org.w3c.dom.HTMLElement

private fun noticeSpec(message: String): Spec = Spec(
    specVersion = 1,
    rendererMin = 1,
    root = SpecNode(id = "host-notice", type = SpecNodeType.TEXT, props = mapOf("value" to SpecValue.StringValue(message))),
)

@Composable
fun AppHost() {
    val endpoints = remember { pageEndpoints() }
    val context = remember {
        val answered = arrayOfNulls<RenderContext>(1)
        val theme = browserTheme()
        RenderContext(
            actions = serverActions(endpoints.action) { answer -> answered[0]?.applyActionAnswer(answer) },
            theme = theme.theme,
            themes = theme.themes,
            initialData = mapOf("theme" to mapOf("notices" to theme.notices)),
        ).also { answered[0] = it; it.shareHost = BrowserShareHost }
    }
    val specFlow = remember { MutableStateFlow(noticeSpec("Loading…")) }
    LaunchedEffect(endpoints.spec) {
        specFlow.value = when (val load = loadSpecFrom(endpoints.spec)) {
            is SpecLoad.Loaded -> load.spec
            is SpecLoad.Failed -> noticeSpec(load.reason)
        }
    }
    Box(Modifier.fillMaxSize()) { RenderSpec(specFlow = specFlow, context = context) }
}

@OptIn(ExperimentalComposeUiApi::class)
fun main() {
    ComposeViewport(documentBody()) { AppHost() }
}

private fun documentBody(): HTMLElement = js("document.body")
