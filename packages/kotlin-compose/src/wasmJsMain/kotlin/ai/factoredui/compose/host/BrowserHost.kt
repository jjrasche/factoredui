package ai.factoredui.compose.host

import ai.factoredui.compose.adapter.ActionHandler
import ai.factoredui.compose.adapter.ActionRegistry
import ai.factoredui.compose.renderer.SpecTheme
import ai.factoredui.compose.renderer.themeNamed
import ai.factoredui.compose.schema.ActionAnswer
import ai.factoredui.compose.schema.Spec
import ai.factoredui.compose.schema.readActionAnswer
import ai.factoredui.compose.share.ShareHost
import ai.factoredui.compose.tokens.applyUserTokens
import ai.factoredui.compose.tokens.readTokenFile
import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

private val browserHttp = HttpClient()

private val specJson = Json { ignoreUnknownKeys = true }

private fun queryParam(name: String): String =
    js("(new URLSearchParams(window.location.search).get(name)) || ''")

private fun metaContent(name: String): String =
    js("(() => { const tag = document.querySelector('meta[name=\"' + name + '\"]'); return (tag && tag.getAttribute('content')) || ''; })()")

private fun resolvedAgainstPage(url: String): String =
    js("(() => { try { return new URL(url, document.baseURI).href; } catch (e) { return url; } })()")

/** The page's endpoints from `?base=`, else `<meta name="factoredui-base" content="...">`, else the page's own folder, resolved to absolute URLs. */
fun pageEndpoints(): AppEndpoints {
    val base = queryParam("base").ifEmpty { metaContent("factoredui-base") }
    val relative = appEndpointsOf(base)
    return AppEndpoints(resolvedAgainstPage(relative.spec), resolvedAgainstPage(relative.action))
}

sealed interface SpecLoad {
    data class Loaded(val spec: Spec) : SpecLoad
    data class Failed(val reason: String) : SpecLoad
}

suspend fun loadSpecFrom(url: String): SpecLoad = runCatching {
    val response = browserHttp.get(url)
    val text = response.bodyAsText()
    if (!response.status.isSuccess()) return SpecLoad.Failed("the spec at $url answered ${response.status.value}: ${text.trim().take(200)}")
    SpecLoad.Loaded(specJson.decodeFromString(Spec.serializer(), text))
}.getOrElse { SpecLoad.Failed("the spec at $url could not be read: ${it.message ?: it::class.simpleName}") }

private suspend fun answerOf(name: String, body: String, actionUrl: String): ActionAnswer =
    runCatching {
        val response = browserHttp.post(actionUrl) {
            contentType(ContentType.Application.Json)
            setBody(body)
        }
        readActionAnswer(name, response.status.value, response.bodyAsText())
    }.getOrElse { ActionAnswer(emptyMap(), "action '$name' could not reach the server: ${it.message ?: it::class.simpleName}") }

fun forwardedAction(name: String, actionUrl: String, onAnswer: (ActionAnswer) -> Unit): ActionHandler = { params ->
    onAnswer(answerOf(name, actionRequestBody(name, params), actionUrl))
}

private class ForwardingActions(private val known: Map<String, ActionHandler>, private val forward: (String) -> ActionHandler) : Map<String, ActionHandler> by known {
    override fun get(key: String): ActionHandler = known[key] ?: forward(key)
}

/** Runs the [known] actions in the page and POSTs every other action to [actionUrl], handing each answer to [onAnswer]. */
fun serverActions(actionUrl: String, known: Map<String, ActionHandler> = emptyMap(), onAnswer: (ActionAnswer) -> Unit): ActionRegistry =
    ForwardingActions(known) { name -> forwardedAction(name, actionUrl, onAnswer) }

private fun queryAsJson(): String =
    js("JSON.stringify(Object.fromEntries(new URLSearchParams(window.location.search).entries()))")

private fun replaceSearch(search: String) {
    js("window.history.replaceState(null, '', window.location.pathname + search + window.location.hash)")
}

private fun encodedComponent(text: String): String = js("encodeURIComponent(text)")

private fun storedText(key: String): String =
    js("(() => { try { return window.localStorage.getItem(key) || ''; } catch (e) { return ''; } })()")

private fun keptInStorage(key: String, text: String): Boolean =
    js("(() => { try { if (text === '') { window.localStorage.removeItem(key); } else { window.localStorage.setItem(key, text); } return true; } catch (e) { return false; } })()")

private fun encodedPair(name: String, value: String): String =
    "${encodedComponent(name)}=${encodedComponent(value).replace("%2C", ",").replace("%3A", ":")}"

/** The browser's address bar and localStorage as the place a spec's `share` list keeps its bindings. */
object BrowserShareHost : ShareHost {
    override fun readQuery(): Map<String, String> =
        Json.parseToJsonElement(queryAsJson()).jsonObject.mapValues { (_, value) -> value.jsonPrimitive.content }

    override fun replaceQuery(query: Map<String, String>) {
        replaceSearch(if (query.isEmpty()) "" else query.entries.joinToString("&", prefix = "?") { (name, value) -> encodedPair(name, value) })
    }

    override fun readStore(key: String): String? = storedText(key).ifEmpty { null }

    override fun writeStore(key: String, value: String?) {
        if (!keptInStorage(key, value.orEmpty())) error("browser storage refused the write")
    }
}

class BrowserTheme(val theme: SpecTheme, val themes: Map<String, SpecTheme>, val notices: List<String>)

private fun prefersDark(): Boolean =
    js("(window.matchMedia && window.matchMedia('(prefers-color-scheme: dark)').matches) ? true : false")

private fun fetchedText(url: String): String =
    js("(() => { try { const request = new XMLHttpRequest(); request.open('GET', url, false); request.send(); return request.status >= 200 && request.status < 300 ? request.responseText : ''; } catch (e) { return ''; } })()")

private fun userTokensText(param: String): String? = (if (param.isNotEmpty()) fetchedText(param) else storedText("factoredui.theme")).ifEmpty { null }

/** The theme from `?theme=`, a DTCG file at `?tokens=` or in `localStorage["factoredui.theme"]`, else the browser's colour scheme. */
fun browserTheme(): BrowserTheme {
    val param = queryParam("tokens")
    val text = userTokensText(param)
    val notices = mutableListOf<String>()
    if (param.isNotEmpty() && text == null) notices += "the theme file '$param' could not be read; the default theme is used."
    val fileMode = text?.let { readTokenFile(it).mode }
    val explicit = queryParam("theme").takeIf { it == "dark" || it == "light" }
    val mode = explicit ?: fileMode ?: if (prefersDark()) "dark" else "light"
    val users = if (text == null) emptyMap() else (fileMode ?: mode).let { forMode -> applyUserTokens(forMode, text).also { notices += it.notices }.let { mapOf(forMode to SpecTheme.from(it.tokens)) } }
    return BrowserTheme(users[mode] ?: checkNotNull(themeNamed(mode)), users, notices)
}
