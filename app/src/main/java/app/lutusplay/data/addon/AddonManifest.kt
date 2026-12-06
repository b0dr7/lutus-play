package app.lutusplay.data.addon

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonPrimitive

@Serializable
data class AddonManifest(
    val id: String,
    val name: String,
    val version: String = "",
    val description: String = "",
    val logo: String? = null,
    val types: List<String> = emptyList(),
    val idPrefixes: List<String> = emptyList(),
    val resources: List<JsonElement> = emptyList(),
    val catalogs: List<AddonCatalog> = emptyList(),
    val behaviorHints: AddonBehaviorHints? = null,
) {
    val resourceNames: Set<String>
        get() = resources.mapNotNullTo(mutableSetOf()) { element ->
            runCatching {
                element.jsonPrimitive.content
            }.getOrElse {
                (element as? JsonObject)?.get("name")?.jsonPrimitive?.content
            }
        }

    val isConfigurable: Boolean
        get() = behaviorHints?.configurable == true || behaviorHints?.configurationRequired == true
}

@Serializable
data class AddonBehaviorHints(
    val configurable: Boolean = false,
    val configurationRequired: Boolean = false,
)

@Serializable
data class AddonCatalog(
    val type: String = "movie",
    val id: String = "",
    val name: String = "",
    val extra: List<JsonElement> = emptyList(),
    val pageSize: Int? = null,
    val showInHome: Boolean? = null,
) {
    /** Extra names this catalog accepts, e.g. `search`, `genre`, `skip`. */
    val extraNames: Set<String>
        get() = extra.mapNotNullTo(mutableSetOf()) { element ->
            (element as? JsonObject)?.get("name")?.jsonPrimitive?.content
        }

    val requiresExtra: Boolean
        get() = extra.any { element ->
            (element as? JsonObject)?.get("isRequired")?.jsonPrimitive?.content == "true"
        }

    val isSearchable: Boolean get() = extraNames.contains("search")
}

@Serializable
data class InstalledAddon(
    val url: String,
    val manifest: AddonManifest,
    val enabled: Boolean = true,
)
