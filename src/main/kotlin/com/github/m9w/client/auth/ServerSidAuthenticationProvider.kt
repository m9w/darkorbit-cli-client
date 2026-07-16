package com.github.m9w.client.auth

import com.github.m9w.feature.timePrefix
import com.github.m9w.metaplugins.AuthenticationProvider
import com.github.m9w.metaplugins.AuthenticationProvider.Companion.deserialize
import com.github.m9w.metaplugins.AuthenticationProvider.Companion.serialize
import com.github.m9w.util.Http
import com.github.m9w.util.Http.Companion.asJson
import com.github.m9w.util.Http.Companion.content
import com.google.gson.Gson

open class ServerSidAuthenticationProvider(protected open val server: String, protected open val sid: String, override val type: ClientType) :
    AuthenticationProvider {
    protected val loginParams: Map<String, Any> by lazy { when (type) {
        ClientType.UNITY -> getUnityLoginParams()
        ClientType.FLASH -> getFlashLoginParams()
    } }
    val userAgent by lazy { when (type) {
        ClientType.UNITY -> "DarkOrbit Unity Client $getLastUnityVersion"
        ClientType.FLASH -> "BigpointClient/$getLastFlashVersion"
    } }

    final override val host get() = loginParams["host"]?.toString() ?: "https://$server.darkorbit.com"
    final override val sessionID get() = loginParams["sessionID"]?.toString() ?: throw RuntimeException("SessionID is null")
    final override val userID: Int get() = loginParams["userID"]?.toString()?.toInt() ?: throw RuntimeException("User is null")
    final override val instanceId: Int get() = loginParams["pid"]?.toString()?.toDouble()?.toInt() ?: throw RuntimeException("InstanceId is null")
    final override var mapId: Int = -1; get() = if (field == -1) loginParams["mapID"]?.toString()?.toInt() ?: 1 else field
    override val serialized: String = serialize("ServerSid", server, sid, type)

    private val getLastUnityVersion: String get() {
        println("[$timePrefix] request unity client version")
        return Http("https://alicdn-oss-prod.darkorbit.com/vc/current.txt").connect.content
    }

    private fun getUnityLoginParams(): Map<String, Any> {
        println("[$timePrefix] request unity map revolution")
        return Http("https://${server}.darkorbit.com/unityApi/login.php")
                .setUserAgent(userAgent)
                .setSid(sid).connect
                .asJson<Map<String, String>>()
                .let { Gson().fromJson<Map<String, Any>>(it["data"], Map::class.java) }
    }

    private val getLastFlashVersion: String get() {
        println("[$timePrefix] request flash client version")
        return Http("https://darkorbit-22-client.bpsecure.com/bpflashclient/windows.x64/repository/Updates.xml").connect.content.substringAfter("<Version>").substringBefore("</Version>")
    }

    private fun getFlashLoginParams(): Map<String, Any> {
        println("[$timePrefix] request flash map revolution")
        val content = Http("https://${server}.darkorbit.com/indexInternal.es?action=internalMapRevolution")
                .setUserAgent(userAgent).setSid(sid).connect.content
        return if (content.contains("flashembed("))
            content.substringAfter("flashembed(").substringBefore(")")
                .let { Gson().fromJson<List<Any>>("[$it]", List::class.java)[2] as Map<String, Any> }
        else "userID\":\"(\\d+)\",\"instanceID\":\"(\\d+)".toRegex().find(content)
                ?.let { mapOf("userID" to it.groupValues[1], "pid" to it.groupValues[2], "sessionID" to sid) }
                ?: throw RuntimeException("Identifiers not found $content")
    }

    companion object {
        fun deserialize(data: String): ServerSidAuthenticationProvider {
            val (server, sid, type) = data.deserialize
            return ServerSidAuthenticationProvider(server, sid, ClientType.valueOf(type))
        }
    }
}
