package com.github.m9w.client.auth

import com.github.m9w.feature.timePrefix
import com.github.m9w.metaplugins.AuthenticationProvider
import com.github.m9w.metaplugins.AuthenticationProvider.Companion.deserialize
import com.github.m9w.metaplugins.AuthenticationProvider.Companion.serialize
import com.github.m9w.util.Http
import com.github.m9w.util.Http.Companion.asJson
import com.google.gson.JsonObject

class ExternalAuthenticationProvider(private val externalIdentifier: String) : AuthenticationProvider {
    private val loginParams: JsonObject by lazy {
        println("[$timePrefix] perform external login for $externalIdentifier")
        Http(System.getenv("external_login_endpoint"), "POST")
            .apply { System.getenv("external_auth_value")?.let { setRawHeaders("Authorization" to it) } }
            .setParams("login" to externalIdentifier)
            .connect.asJson<JsonObject>()
    }

    override val host get() = loginParams["host"]?.asString ?: throw RuntimeException("host is null")
    override val sessionID get() = loginParams["sessionID"]?.asString ?: throw RuntimeException("SessionID is null")
    override val userID: Int get() = loginParams["userID"]?.asInt ?: throw RuntimeException("User is null")
    override val instanceId: Int get() = loginParams["pid"]?.asInt ?: throw RuntimeException("InstanceId is null ")
    override val type: ClientType get() = loginParams["type"].asString?.let(ClientType::valueOf) ?: ClientType.FLASH
    override var mapId: Int = -1; get() = if (field == -1) loginParams["mapID"]?.asInt ?: 1 else field
    override val serialized: String = serialize("External", externalIdentifier)

    companion object {
        fun getAccounts(): List<String> = Http(System.getenv("external_accounts_endpoint"))
                .apply { System.getenv("external_auth_value")?.let { setRawHeaders("Authorization" to it) } }
                .connect.asJson<List<String>>()

        fun deserialize(data: String) = ExternalAuthenticationProvider(data.deserialize[0])
    }
}
