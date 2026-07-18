import com.github.m9w.client.GameEngine
import com.github.m9w.metaplugins.AuthenticationProvider
import com.github.m9w.metaplugins.AuthenticationProvider.Companion.deserialize
import com.github.m9w.client.auth.ClientType
import com.github.m9w.client.auth.ExternalAPI
import com.github.m9w.client.auth.ExternalAuthenticationProvider
import com.github.m9w.client.auth.LoginPasswordAuthenticationProvider
import com.github.m9w.client.auth.ServerSidAuthenticationProvider
import com.github.m9w.client.auth.StaticAuthenticationProvider
import com.github.m9w.context.context
import com.github.m9w.feature.annotations.OnEvent
import com.github.m9w.feature.annotations.SystemEvents

class AuthModule : AuthenticationProvider {
    private lateinit var result: String
    private val gameEngine: GameEngine by context
    private lateinit var downstreamProvider: AuthenticationProvider

    override val userID: Int get() = downstreamProvider.userID
    override val host: String get() = downstreamProvider.host
    override val sessionID: String get() = downstreamProvider.sessionID
    override val instanceId: Int get() = downstreamProvider.instanceId
    override var mapId: Int get() = downstreamProvider.mapId
        set(value) { downstreamProvider.mapId = value }
    override val type: ClientType get() = downstreamProvider.type
    override val serialized: String get() = downstreamProvider.serialized

    @OnEvent(SystemEvents.ON_AUTH_SELECT_EVENT)
    private fun auth(credentials: String) {
        val (method, data) = credentials.deserialize
        downstreamProvider = when (method) {
            "External" -> ExternalAuthenticationProvider.deserialize(data).also { ExternalAPI.notify(this, gameEngine) }
            "LoginPassword" -> LoginPasswordAuthenticationProvider.deserialize(data)
            "ServerSid" -> ServerSidAuthenticationProvider.deserialize(data)
            "Static" -> StaticAuthenticationProvider.deserialize(data)
            else -> throw IllegalArgumentException("Unknown method: $method")
        }

        result = runCatching { downstreamProvider.userID }.exceptionOrNull()?.message ?: let { gameEngine.state = GameEngine.State.NOT_CONNECTED; "done" }
    }

    override fun toString(): String = "AuthModule($userID) :: $result"
}
/** @m9w/darkorbit-cli-client
 * m3a4Zny85AyOYTD4iEiHR6KgOao9yLMw8Me/KXo+0ixVgPAn7d/MreYDHFQaeUDfKTIulJryvVhNTZEbJax7QS0Xlno8vk5eyS5h
 * ipmFzXkSa6jDNi4AyVxwfYVTz+Vsk+g8y4egNmiluRMW8/vSogX7JZKdRmNEwx+oxPQy8w+RqJeOvJvJJbUKvSaGkQhmMQgDzIR8
 * EstWHOcxedadtc4fXW7ZLZCc5pS2qX1wtTysNYgx5q5zoqZ89qXv6JV7VC+xLMqZ+zHW5CSD2IF0SAFvhLeSYlfQl9EMdC8SKKfg
 * MdPkMpnCHlR0hiAx2LHVNOvrMlPVs8T6+lH1mAhHkZzwxEkMJk4bUzHNohDtINxmRWpIyzHYWZGh11x7GPxWsQ2vqTuNC8QKnEDn
 * qIvq8y48Bq/wqCWZtWBpqVqGKs4bb/h2lDMh9QoRgqho22i9hgI7AQQFk4PPQu2VeXo1L6gJBZEIEv/XQJUidkGB5Z1qOiyzOCq0
 * rYSn3tg/gsY71Flu2ywWwEBq2bjxBBlWmD/jH0bm64+zf/wzT/zaMq6ws2QgXfX1Ivh5o/PNiTa4vQEmQrQV8kTri4yZBn80nZev
 * GspeyZlp8wPB+VTe/LeljdwDiNxMFB5Zoii0tojzB26M66LylBbod0IOAscoH870g26XsTMw2vtd38bkHKo=
 * */