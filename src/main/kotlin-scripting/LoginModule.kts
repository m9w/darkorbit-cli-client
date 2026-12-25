import com.darkorbit.*
import com.github.m9w.client.GameEngine
import com.github.m9w.context.context
import com.github.m9w.context.optionalContext
import com.github.m9w.feature.annotations.OnEvent
import com.github.m9w.feature.annotations.OnPackage
import com.github.m9w.feature.annotations.SystemEvents
import com.github.m9w.feature.timePrefix
import com.github.m9w.feature.waitMs
import com.github.m9w.feature.waitOnPackage
import com.github.m9w.metaplugins.AuthenticationProvider
import com.github.m9w.metaplugins.EntitiesModule
import com.github.m9w.metaplugins.proxy.ProxyModule
import com.github.m9w.protocol.ProtocolParser
import com.github.m9w.util.printlnErr
import java.io.InterruptedIOException

class LoginModule {
    private var unsuccessfulLoginCount = 0
    private val engine: GameEngine by context
    private val authentication: AuthenticationProvider by context
    private val proxy: ProxyModule? by optionalContext
    private val entities: EntitiesModule by context

    @OnEvent(SystemEvents.ON_CONNECT)
    suspend fun onConnect() {
        if (GameEngine.State.CONNECTING != engine.state) return
        engine.state = GameEngine.State.NO_LOGIN

        val versionCommand = try {
            waitOnPackage<VersionCommand>(timeout = 5000) {
                engine.send<VersionRequest> { version = ProtocolParser.getVersion() }
            }
        } catch (e: InterruptedIOException) {
            proxy?.degradationReport()
            engine.reconnect("[LoginModule] Version timeout :: $e", 1000, false)
            return
        }

        if (!versionCommand.equal) {
            engine.disconnectTemporary("[LoginModule] Wrong packet version")
            println("[$timePrefix] [${authentication.userID}] [LoginModule] Close, server expected ${versionCommand.version}, client is ${ProtocolParser.getVersion()}")
            ProtocolParser.reload()
            println("[$timePrefix] [${authentication.userID}] [LoginModule] Protocol updated to latest version ${ProtocolParser.getVersion()}")
            engine.state = GameEngine.State.NOT_CONNECTED
            return
        } else println("[$timePrefix] [${authentication.userID}] [LoginModule] Version OK. Perform login request...")

        val loginResponse = try {
            waitOnPackage<LoginResponse>(timeout = 5000) {
                engine.send<LoginRequest> {
                    factionID = entities.heroOrNull?.faction?.ordinal?.toShort() ?: 0
                    userID = authentication.userID
                    sessionID = authentication.sessionID
                    instanceId = authentication.instanceId
                    version = "do-lz4-block-v3"
                    isMiniClient = true
                }
            }
        } catch (e: InterruptedIOException) {
            proxy?.degradationReport()
            printlnErr("[$timePrefix] [${authentication.userID}] [LoginModule] Login response timeout :: $e")
            engine.reconnect("[LoginModule] Login timeout", 5000, false)
            return
        }

        if (loginResponse.status == LoginResponseStatus.Success) println("[$timePrefix] [${authentication.userID}] [LoginModule] Login passed. Waiting init")
        else println("[$timePrefix] [${authentication.userID}] Login response = ${loginResponse.status}")

        unsuccessfulLoginCount++
        when (loginResponse.status) {
            LoginResponseStatus.Success -> unsuccessfulLoginCount = 0
            LoginResponseStatus.ShipIsDestroyed -> engine.state = GameEngine.State.DESTROYED
            LoginResponseStatus.Error,
            LoginResponseStatus.ShuttingDown,
            LoginResponseStatus.WrongServer,
            LoginResponseStatus.PlayerIsLoggedOut, //TODO: perform relogin
            LoginResponseStatus.InvalidSessionId, //TODO: perform relogin
            LoginResponseStatus.InvalidData -> engine.reconnect("[LoginModule] Status: ${loginResponse.status}", 5000)
            LoginResponseStatus.IPRestricted -> { proxy?.ipRestricted(); engine.reconnect("[LoginModule] IPRestricted", keepProxy = false) }
            LoginResponseStatus.WrongInstanceId -> engine.stop("WrongInstanceId")
        }
    }

    @Suppress("unused")
    @OnPackage
    private fun onInit(init: ShipInitializationCommand) {
        engine.send<ReadyRequest> { readyType = ReadyMessage.MAP_LOADED_2D; readyTypeStr = "2D 1920x1017 .root1.instance469.MainClientApplication0.ApplicationSkin2.Group3.Group4.Main5.instance55083" }
        engine.send<ReadyRequest> { readyType = ReadyMessage.UI_READY; readyTypeStr = "2D 1920x1017 .root1.instance469.MainClientApplication0.ApplicationSkin2.Group3.Group4.Main5.instance55083" }
        engine.send<LegacyModule> { message = "LF|w" }
        engine.send<AudioSettingsRequest> { voice = 0; music = 0; sound = 0; playCombatMusic = false }
        engine.state = engine.initState
        println("[$timePrefix] [${authentication.userID}] [LoginModule] Init passed")
    }

    @OnEvent(SystemEvents.ON_STATE_CHANGED)
    private suspend fun onDisconnect() {
        if (engine.state != GameEngine.State.DISCONNECTED) return
        if (unsuccessfulLoginCount > 0) proxy?.degradationReport()
        if (unsuccessfulLoginCount in 5..10) {
            println("Unsuccessful attempts > 5, wait 10 sec to next connect")
            waitMs(10000)
        } else if (unsuccessfulLoginCount > 10) {
            println("Unsuccessful attempts > 10, wait 60 sec to next connect")
            waitMs(60000)
        } else waitMs(1000)
        engine.state = GameEngine.State.NOT_CONNECTED
    }

    @OnPackage
    fun mapUpdate(l: LegacyModule) {
        if (l.message.startsWith("0|i|")) authentication.mapId = l.message.removePrefix("0|i|").toInt()
    }

    @OnPackage
    suspend fun onRelogin(l: ReloginCommand) {
        authentication.mapId = l.mapID
        engine.send<ChannelCloseRequest> { close = true }
        engine.reconnect("[ReloginCommand] Received relogin command", l.delayInMillis.toLong())
    }
}
/** @m9w/darkorbit-cli-client
 * mllhVAtcYuheMG0qxfE4DEiktgyYkH8ASGQAMF6GtCj8QO7o//9h8P4Gtxl2dQOFqWbCShHFy3Vol037/CmxTS6SwepRBWUvmsuO
 * SZYCB2XeAjDA0wcwox9xlBoiu8goJLPvyvFPpS7WuSsStOnvm25b1NUrKpU0aJJxzomNkUIsbTgePZhidBt8KHfdqgt01pPA2Vvi
 * Leur5MqsnJZXtu5NoKTpVc3IAYgZXBJ6C0TvdamtsGWhu/p7iOLI+cDEBK39QrGWD93nCxv8DsLUUezjfh2ow7u3wuZ6zUFGoey0
 * d8pdpnPfOKpil/a1Z6PIEv57a/L3wCfMNImQjto4abE3aH0FT5JC4wjzCwGE/SQy9DiBbSnp3GHc4POIt4KjB3ZB1UZZF04Eg9Wz
 * qeUvOymbmEuqbbG4GdlRPJ4JtyhhkU4pUZqy4XGMFyhBsZm7eyvNBllRNNc1lMc/f2D28oHcPpSY69kDqa5tSHQRq1qIXcPvrcaH
 * mZHwset6+TLNvqNnTRqB+MO1nqjqXYGRm7W9LGckGl+takQOXMdkW4co0y1myTES0ihszo9ucAV0yCPb75bFjDpdnpo/11hMA+vT
 * bt3xIGowCpf1behpvP8O+9YtJkZ9AHQq8Z34kfi/GgA0Y4hDRflUppJ6fwAgjNXaD/eDHPBJ+AtIOk5UF5c=
 * */