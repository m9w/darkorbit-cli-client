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
        val (authType, data) = credentials.deserialize
        downstreamProvider = when (authType) {
            "External" -> ExternalAuthenticationProvider.deserialize(data).also { ExternalAPI.notify(it, gameEngine) }
            "LoginPassword" -> LoginPasswordAuthenticationProvider.deserialize(data)
            "ServerSid" -> ServerSidAuthenticationProvider.deserialize(data)
            "Static" -> StaticAuthenticationProvider.deserialize(data)
            else -> throw IllegalArgumentException("Unknown auth type: $authType")
        }

        result = runCatching { downstreamProvider.userID }.exceptionOrNull()?.message ?: let { gameEngine.state = GameEngine.State.NOT_CONNECTED; "done" }
    }

    override fun toString(): String = "AuthModule($userID) :: $result"
}
/** @m9w/darkorbit-cli-client
 * aTMMxRDsNxt7W9vcvNen2SdN/cs6YhjfaCfA3HQfG8q8cOes+XUoOGUFSxew3yYVPfFJmQ4qVV6eItJez0fImXU7sMai9eF1IPam
 * YgAUiJdtm8j/cGnfiu7PtJbbIHOLkEMzMMNXCH0TZPPzZQIkhlYOdAbjDpo5ViA4VZ8o/VztfcnEhzSb0kalIBjcoLZvWHW4+/MM
 * VvlQKTS97D4GpwnqHScl2rE9Jf5b3rGYaYrgG1yTO+GKx+eQjTKmPbt1v6rZ6iyDLChiuN+QH57U48KoHHpzMm66u4NAzkQmXWYU
 * 7jYd4Qa8FHDsjWnO9s5rtVjqfc1rY36Y25B9inlFEGvygtxa8dkjObizsSlDMl5I1EkME09l1W66nJ2bvPzpvkQtR0rFuR21Re3b
 * ZPubm9obRSuAkV5Kw7bnIA6rQwcJXzU1KyoVoP44f1kt3gx8CxiBXgtsTB2AKGrFhNeGB+YxM4z2GH9/2TFmeeYWkA0e295tyisq
 * Pp4RjKTuxpD1jK3s8Fyx//nYibLCdQXgxcig9B44QKEhsehWCfA03EBHUqbopMQYSKGS3sNKt5dVLpHoaNyNd0UURALLNfdQKorG
 * U3MwgBPRDDdsewsli+F0kP1mj2yc3n0XS0UfMce+nWBI8xajL2Y4JJh5/a6p0RpNtscOrS+fu7yOjiQCngM=
 * */