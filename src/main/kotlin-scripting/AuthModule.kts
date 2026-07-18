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
 * KLxtdv6ZtwINdCkxCBQ/6xQOu7Ou3wcbpzwyNpziMjXhyPMrvkIQsNbzia3CaAxJolx4YAd+erF2ZwKh8OZg06Wyaimhqo0fiwMj
 * iDRtl283hJkKC1o+Wpldvbl1N73+82vlImLXVSKTvxXiuuz43PI7FS+K4jcIrZb5RfxCMi/PGuVu1Z+KC6k9TDqVz8HzY2y8V9P6
 * h32QEbawJ2OWJdXy5bkrP6PwpPl6aUTteMbg4zRkPWhYZt5bn7V+qDUqu7nindiT+yiWSaCSQiXNeC6UiGFe+gNA3p/D3PjldlvY
 * qv93MozQWFFxyVb5J4stfU5JGFnpkXmSuSst7ouDOTJ1f2cLaqzntHtg0M4QbIYiZH6uIN58tm7g2QY3K451+vIKpGzVLZsZVHWI
 * glytagL1uP3xkEB4yzDNugUDXXvFJBDaoQ6G3g1foxknOTUe1wGsNyyObjRUu4lPotiXbH8QQyBzWTAtl2HqvKeC+FeGtPauj0mz
 * 5ApDPE+OLWhGuwRyNYCEluqm0EAl+7tpIvRiLQb2HHYHXbCSMwcFG6afNPAgGI1iNmDSZDjaDCP5dLtUHSa+TH46Eeh+KM2zRzRM
 * WppJ3P+Rz+2521T7NUkyD+k8ys5Rapm8PDuC3kirE/88clwPXqhafFcNRPCwQAQiAntilMo3l3Ct8ZX6gRg=
 * */