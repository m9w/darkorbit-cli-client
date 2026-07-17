package com.github.m9w.client.auth

import com.github.m9w.feature.timePrefix
import com.github.m9w.util.Http
import com.github.m9w.util.Http.Companion.asJson
import com.github.m9w.util.isTimeout
import com.google.gson.JsonObject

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
}