package app.ocmobile.data

import app.ocmobile.Graph
import app.ocmobile.api.AgentInfo
import app.ocmobile.api.EventHub
import app.ocmobile.api.ModelInfo
import app.ocmobile.api.OpenCodeApi
import app.ocmobile.api.ProviderInfo
import app.ocmobile.api.ProvidersResponse
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

/** Connected providers, their models and agents: what model selection needs. */
class Catalog(private val api: OpenCodeApi, private val prefs: Prefs, private val events: EventHub) {
    val providers = MutableStateFlow<List<ProviderInfo>>(emptyList())
    val agents = MutableStateFlow<List<AgentInfo>>(emptyList())
    /** Commands and skills for the "/" menu in the input. */
    val commands = MutableStateFlow<List<app.ocmobile.api.NamedItem>>(emptyList())
    val loaded = MutableStateFlow(false)
    private var defaults: Map<String, String> = emptyMap()
    /** Being disconnected now: out of every list at once, also when the server, still busy with it, lists them again. */
    private val leaving = MutableStateFlow<Set<String>>(emptySet())

    private fun sorted(r: ProvidersResponse) = ZenLive.prune(r.providers).filter { it.id !in leaving.value }.sortedWith(compareBy({ rank(it.id) }, { it.name }))

    /**
     * Takes a provider off: its key goes and it is switched off in the settings. The last one used to come back,
     * because an empty answer was taken for a server still starting, and a refusal of the server was never told.
     */
    suspend fun disconnect(id: String) {
        leaving.value += id
        val before = providers.value
        providers.value = before.filter { it.id != id }
        ensureSelection()
        try {
            val builtIn = id != FreeModels.COPILOT_ID && id != FreeModels.POLLINATIONS_ID && !CustomProviders.isCustom(id, api.config())
            if (builtIn) api.removeAuth(id)
            // switched off too: Go and Zen share one console key, so with the free OpenCode models still
            // connected the server kept offering Go's models after its key was gone
            CustomProviders.remove(id)
            if (!Graph.devices.isRemote) Vault.save()
        } catch (e: Throwable) {
            leaving.value -= id
            if (providers.value.none { it.id == id }) providers.value = (providers.value + before.filter { it.id == id }).sortedWith(compareBy({ rank(it.id) }, { it.name }))
            throw e
        }
        refresh()
        leaving.value -= id
    }

    fun start() {
        // the models of the last time are there at once; the server's own list replaces them when it is up
        Graph.scope.launch {
            val r = StartCache.providers() ?: return@launch
            if (providers.value.isEmpty() && !Graph.devices.isRemote) { providers.value = r.providers; defaults = r.default; loaded.value = true }
        }
        Graph.scope.launch { events.generation.collect { if (it > 0) refresh() } }
    }

    suspend fun refresh() {
        runCatching {
            val r = api.connectedProviders()
            val list = sorted(r)
            // a server that has just started (or came back after Android killed it) can answer before its models
            // are loaded: an empty answer doesn't wipe the list, it is asked again a little later
            if (list.none { it.models.isNotEmpty() } && (providers.value.any { it.models.isNotEmpty() } || Graph.prefs.hasModel)) retryEmpty() else {
                providers.value = list
                defaults = r.default
                loaded.value = true
                if (!Graph.devices.isRemote) StartCache.keep(ProvidersResponse(list, r.default))
            }
        }.onFailure { retryEmpty() } // the server not answering yet: same, try again shortly
        runCatching { agents.value = api.agents().filter { !it.hidden && it.mode != "subagent" } }
        runCatching { commands.value = api.commands().sortedWith(compareBy({ if (it.source == "skill") 0 else 1 }, { it.name })) }
        ensureSelection()
        ZenLive.refresh { providers.value = ZenLive.prune(providers.value); ensureSelection() }
    }

    private var retrying: kotlinx.coroutines.Job? = null

    /** Asks again after 3, 6, 12, 24 and 48 seconds; when it is still empty after that, the list really is empty. */
    private fun retryEmpty() {
        if (retrying?.isActive == true) return
        retrying = Graph.scope.launch {
            for (wait in listOf(3_000L, 6_000L, 12_000L, 24_000L, 48_000L)) {
                kotlinx.coroutines.delay(wait)
                val r = runCatching { api.connectedProviders() }.getOrNull() ?: continue
                val list = sorted(r)
                if (list.any { it.models.isNotEmpty() }) { providers.value = list; defaults = r.default; loaded.value = true; ensureSelection(); return@launch }
            }
            runCatching { api.connectedProviders() }.getOrNull()?.let { providers.value = sorted(it); defaults = it.default }; loaded.value = true
        }
    }

    /**
     * While the model menu is open with nothing in it, asks the server every few seconds (#30): opened before the
     * server was up, after the retries above had given up, it said "No connected providers yet" for good.
     */
    suspend fun askWhileEmpty() {
        while (providers.value.none { it.models.isNotEmpty() }) {
            runCatching { api.connectedProviders() }.getOrNull()?.let { r ->
                val list = sorted(r)
                if (list.any { it.models.isNotEmpty() }) { providers.value = list; defaults = r.default; loaded.value = true; ensureSelection() }
            }
            if (providers.value.none { it.models.isNotEmpty() }) kotlinx.coroutines.delay(2_500)
        }
    }

    private fun rank(id: String) = when (id) { "opencode-go" -> 0; "opencode" -> 1; "anthropic" -> 2; "openai" -> 3; else -> 5 }

    fun model(providerId: String, modelId: String): ModelInfo? =
        providers.value.firstOrNull { it.id == providerId }?.models?.get(modelId)

    fun provider(id: String): ProviderInfo? = providers.value.firstOrNull { it.id == id }

    /** The provider's name for people, its id when the server has none. */
    fun providerName(id: String): String = provider(id)?.name?.ifBlank { null } ?: id

    /** If the selected model is gone (first launch or the provider was disconnected), take the best available one. */
    private fun ensureSelection() {
        val list = providers.value
        // the chosen model's provider is being taken off and nothing is left: no model rather than one that can't answer
        if (list.isEmpty()) { if (prefs.providerId in leaving.value) { prefs.providerId = ""; prefs.modelId = ""; prefs.variant = "" }; return }
        if (prefs.hasModel && model(prefs.providerId, prefs.modelId) != null) return
        for (p in list) {
            val m = defaults[p.id]?.let { p.models[it] } ?: p.models.values.firstOrNull() ?: continue
            prefs.providerId = p.id; prefs.modelId = m.id; prefs.variant = ""
            return
        }
    }

    /** After a provider is connected, select its model: prefer fast ("flash") ones and the server's recommended ones. */
    fun selectBestFor(providerId: String) {
        val p = provider(providerId) ?: return
        val m = defaults[providerId]?.let { p.models[it] }
            ?: p.models.values.filter { it.id.contains("flash", true) && !it.id.contains("lite", true) }.maxByOrNull { it.id }
            ?: p.models.values.firstOrNull() ?: return
        prefs.providerId = p.id; prefs.modelId = m.id; prefs.variant = ""
    }

    fun selectedLabel(): String {
        val m = model(prefs.providerId, prefs.modelId)
        return m?.name?.takeIf { it.isNotBlank() } ?: prefs.modelId.ifBlank { "Select model" }
    }
}
