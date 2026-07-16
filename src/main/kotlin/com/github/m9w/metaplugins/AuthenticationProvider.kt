package com.github.m9w.metaplugins

import com.github.m9w.client.auth.ClientType
import com.github.m9w.client.auth.ExternalAuthenticationProvider
import com.github.m9w.client.auth.LoginPasswordAuthenticationProvider
import com.github.m9w.client.auth.ServerSidAuthenticationProvider
import com.github.m9w.client.auth.StaticAuthenticationProvider
import com.github.m9w.feature.Classifier
import com.github.m9w.feature.timePrefix
import com.github.m9w.util.isTimeout
import java.net.InetSocketAddress
import java.net.URI
import java.nio.charset.StandardCharsets
import kotlin.io.encoding.Base64

interface AuthenticationProvider : Classifier<AuthenticationProvider> {
    val userID: Int
    val host: String
    val sessionID: String
    val instanceId: Int
    var mapId: Int
    val address: InetSocketAddress get() = getMapAddress(host, mapId)
    val type: ClientType

    val serialized: String

    companion object {
        //Map<Server, <creation time, <MapId, IP>>>
        private val cache = HashMap<String, Pair<Long, Map<Int, InetSocketAddress>>>()
        private val mapRegex = Regex("""<map\s+id="(\d+)">.*?<gameserverIP>([^<]+)</gameserverIP>.*?</map>""", RegexOption.DOT_MATCHES_ALL)
        fun byServerSid(server: String, sessionID: String, clientType: ClientType) =
            ServerSidAuthenticationProvider(server, sessionID, clientType)
        fun byLoginPassword(login: String, password: String, clientType: ClientType) =
            LoginPasswordAuthenticationProvider(login, password, clientType)
        fun byLoginExternal(login: String) = ExternalAuthenticationProvider(login)
        fun byStatic(userID: Int, server: String, sessionID: String, instanceId: Int, mapId: Int = 1, clientType: ClientType) =
            StaticAuthenticationProvider(userID, server, sessionID, instanceId, mapId, clientType)

        @Synchronized
        fun getMapAddress(host: String, mapId: Int): InetSocketAddress = cache.compute(host) { host, value ->
            if (value == null || isTimeout(value.first, min = 15)) requestServers(host)
            else value
        }?.second[mapId] ?: throw IllegalArgumentException("Map $mapId not found")


        fun requestServers(host: String): Pair<Long, Map<Int, InetSocketAddress>> {
            println("[${timePrefix}] Refresh server addresses for $host")
            return URI("$host/spacemap/xml/maps.php").toURL().readBytes()
                .let(::String)
                .let { mapRegex.findAll(it) }
                .associate {
                    it.groupValues[2].split(":").let { (host, port) ->
                        it.groupValues[1].toInt() to findReachableIp(host, port.toInt())
                    }
                }
                .let { System.currentTimeMillis() to it }
        }

        fun findReachableIp(host: String, port: Int): InetSocketAddress {
            return InetSocketAddress(host, port)
            /*
            InetAddress.getAllByName(host).forEach {
                if (it.isReachable(15000))
                    return InetSocketAddress(host, port)
                else println("A record ${it.hostAddress} of $host is not reachable")
            }
            throw IllegalArgumentException("Host $host is unreachable")
            */
        }

        fun serialize(method: String, vararg args: Any): String = method.toBase64 + ":" + args.joinToString(":") { it.toString().toBase64 }.toBase64

        val String.toBase64: String get() = Base64.Default.encode(toByteArray(StandardCharsets.UTF_8))

        val String.deserialize get() = split(":").map { Base64.Default.decode(it).toString(StandardCharsets.UTF_8) }
    }
}