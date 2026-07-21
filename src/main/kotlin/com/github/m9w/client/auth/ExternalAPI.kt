package com.github.m9w.client.auth

import com.github.m9w.client.GameEngine
import com.github.m9w.feature.timePrefix
import com.github.m9w.metaplugins.AuthenticationProvider
import com.github.m9w.util.Http
import com.github.m9w.util.Http.Companion.asJson
import com.github.m9w.util.Http.Companion.content
import com.github.m9w.util.isTimeout
import com.google.gson.JsonObject
import java.util.Collections
import java.util.WeakHashMap
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

object ExternalAPI {
    var endpoint: String = System.getenv("external_endpoint")
    var auth_value: String? = System.getenv("external_auth_value")

    private val cache: MutableMap<String, Pair<JsonObject, Long>> = mutableMapOf()

    fun getMapRevolution(key: String): JsonObject {
        cache[key]?.let { if (isTimeout(it.second, min=10)) return it.first }
        synchronized(cache) {
            println("[$timePrefix] perform external login for $key")
            return Http(endpoint, "POST")
                .apply { auth_value?.let { setRawHeaders("Authorization" to it) } }
                .setParams("login" to key)
                .connect
                .asJson<JsonObject>()
                .also { cache[key] = it to System.currentTimeMillis() }
        }
    }

    fun getAccounts(): List<String> {
        println("[$timePrefix] Request external accounts")
        return Http(endpoint)
            .apply { auth_value?.let { setRawHeaders("Authorization" to it) } }
            .connect
            .asJson<List<String>>()
    }

    private val available = WeakHashMap<AuthenticationProvider, GameEngine>().let(Collections::synchronizedMap)

    private fun notifyUsage() {
        runCatching {
            val keys = available.filter { it.value.network?.isAlive() == true }
                .mapNotNull { it.key as? ExternalAuthenticationProvider }
                .map {it.externalIdentifier}
                .distinct()
            if (keys.isEmpty()) return@runCatching null
            val content = Http(endpoint, "PATCH")
                .apply { auth_value?.let { setRawHeaders("Authorization" to it) } }
                .setJsonBody(keys)
                .connect.content
            if (content != "OK") println("[$timePrefix] Notify error: $content")
        }.onFailure { it.printStackTrace() }
    }

    fun notify(module: AuthenticationProvider, gameEngine: GameEngine) {
        available[module] = gameEngine
    }

    private val e = Executors.newSingleThreadScheduledExecutor { Thread(it, "ExternalAPI").apply { isDaemon = true } }

    init {
        e.scheduleWithFixedDelay(::notifyUsage, 60L, 60L, TimeUnit.SECONDS)
    }
}