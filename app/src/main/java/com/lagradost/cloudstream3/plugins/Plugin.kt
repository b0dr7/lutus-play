package com.lagradost.cloudstream3.plugins

import com.lagradost.cloudstream3.MainAPI

/**
 * Base class CloudStream extensions implement. Their `open()` registers one or
 * more providers through [registerMainAPI].
 */
open class Plugin {
    open fun open() {}

    open fun beforeLoad() {}

    fun registerMainAPI(api: MainAPI) {
        CloudstreamRegistry.register(api)
    }
}

/** Collects providers registered by extensions loaded in this process. */
object CloudstreamRegistry {
    private val providers = mutableListOf<MainAPI>()

    @Synchronized
    fun register(api: MainAPI) {
        providers.removeAll { it::class.java.name == api::class.java.name }
        providers.add(api)
    }

    @Synchronized
    fun snapshot(): List<MainAPI> = providers.toList()

    @Synchronized
    fun clear() {
        providers.clear()
    }
}
