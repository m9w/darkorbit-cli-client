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
 * mQrf1xxddjkh9UFEp9hzdN4WU1Zw2cf7yZGq20oUUkOZ+BQAMillxSYl/6kN8p5fSMYrQrDvGixU56PMZDsfOsLpOYDchghTGder
 * 7S9ihkI99Z9zsJg4xsB9GzKQgzmh9SWaL6Ea6sHXxSezrfG2qm5sGNlWWGXoqDIfw4kbm/I9yuCaOCb3YSwurhwdEwCjKuaAfG2o
 * XCYE7ymK6zE6/zBMt6zcfwVrd2qwguNrmqDDOcUBFujvbIfmT5QnBNfzVatGBWoFTPae7cIb+5wVdxvYbKoqY6fgEFGo/Z/CfeHZ
 * 9r5wRpS0ukU5vLbqaD7b6nlzdqaTWEPzutD+zTY6hzNXsz8eZrYwKu7yfvp510sQSK0/D817UJthE7s5F8Vm2183bSgdyfWlufua
 * GprG0TonT8ZtEcsT4oldeyZtoKwwdZXkD2tFYAUkGi0RhNQlpdxkXiEU6EUJFgysms1qWlhWiSIo4kTxy4bG61fJdNyyVN5hdZnJ
 * TrDY8Q9NGSCJrEcagOh9KWB/rmZb5IPmMqWOpg9691/lRk8DzCEay3v0hBPCP4wcl4TaMJhFTn5Yni74x7M9wnK945tBX+Yu7aNF
 * YD+Ye/uI5aYaluyhKE2SVFsi50Z1nqmYB+W/s607M5vYMn7nnoo6uI0LQX6fk6WAxJs6WIWxcU7Z8J11GZE=
 * */