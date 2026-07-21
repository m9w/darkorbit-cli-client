import com.darkorbit.*
import com.github.m9w.client.GameEngine
import com.github.m9w.context.context
import com.github.m9w.context.optionalContext
import com.github.m9w.feature.Scheduler
import com.github.m9w.feature.annotations.OnEvent
import com.github.m9w.feature.annotations.OnPackage
import com.github.m9w.feature.annotations.SystemEvents
import com.github.m9w.feature.timePrefix
import com.github.m9w.feature.waitMs
import com.github.m9w.feature.waitOnPackage
import com.github.m9w.metaplugins.AuthenticationProvider
import com.github.m9w.metaplugins.proxy.ProxyModule
import com.github.m9w.protocol.ProtocolParser
import java.io.InterruptedIOException

class LoginModule {
    private var unsuccessfulLoginCount = 0

    private val scheduler: Scheduler by context
    private val engine: GameEngine by context
    private val authentication: AuthenticationProvider by context
    private val proxy: ProxyModule? by optionalContext

    @OnEvent(SystemEvents.ON_CONNECT)
    suspend fun onConnect() {
        if (GameEngine.State.CONNECTING != engine.state) return
        engine.state = GameEngine.State.NO_LOGIN
        val versionCommand = waitOnPackage<VersionCommand> {
            engine.send<VersionRequest> { version = ProtocolParser.getVersion() }
        }
        if (versionCommand.equal) {
            val status = try {
                gameLogin()
            } catch (e: InterruptedIOException) {
                if (GameEngine.State.CONNECTING != engine.state && engine.network?.isAlive() == true) return
                proxy?.degradationReport()
                engine.reconnect("[LoginResponse] Timeout", 5000, false)
            }
            if (unsuccessfulLoginCount > 0) println("Connection error: $status")
        } else {
            engine.disconnectTemporary("Wrong packet version")
            println("Close, server expected ${versionCommand.version}, client is ${ProtocolParser.getVersion()}")
            ProtocolParser.reload()
            println("Protocol updated to latest version ${ProtocolParser.getVersion()}")
            engine.state = GameEngine.State.NOT_CONNECTED
        }
    }

    private suspend fun gameLogin(delayBefore: Long = 0): LoginResponseStatus {
        scheduler.cancelWaitMs("LoginModule_gameLogin")
        delayBefore.takeIf { it > 0 }?.let { waitMs(it, "LoginModule_gameLogin") }
        val loginResponse = waitOnPackage<LoginResponse>(timeout = 15000) {
            engine.send<LoginRequest> {
                userID = authentication.userID
                sessionID = authentication.sessionID
                instanceId = authentication.instanceId
                isMiniClient = true
            }
        }
        unsuccessfulLoginCount++
        if (loginResponse.status != LoginResponseStatus.Success) println("[$timePrefix] [${authentication.userID}] Login response = ${loginResponse.status}")
        when (loginResponse.status) {
            LoginResponseStatus.Success -> unsuccessfulLoginCount = 0
            LoginResponseStatus.ShipIsDestroyed -> engine.state = GameEngine.State.DESTROYED
            LoginResponseStatus.Error,
            LoginResponseStatus.ShuttingDown,
            LoginResponseStatus.WrongServer,
            LoginResponseStatus.PlayerIsLoggedOut,
            LoginResponseStatus.InvalidSessionId -> engine.reconnect("[LoginResponse] InvalidSessionId")
            LoginResponseStatus.InvalidData -> return gameLogin(1000)
            LoginResponseStatus.IPRestricted -> { proxy?.ipRestricted(); engine.reconnect("[LoginResponse] IPRestricted", keepProxy = false) }
            LoginResponseStatus.WrongInstanceId -> engine.stop("WrongInstanceId")
        }
        return loginResponse.status
    }

    @OnPackage
    private fun onInit(init: ShipInitializationCommand){
        engine.send<ReadyRequest> { readyType = ReadyMessage.MAP_LOADED_2D; readyTypeStr = "2D 1920x1017 .root1.instance469.MainClientApplication0.ApplicationSkin2.Group3.Group4.Main5.instance55083" }
        engine.send<ReadyRequest> { readyType = ReadyMessage.UI_READY; readyTypeStr = "2D 1920x1017 .root1.instance469.MainClientApplication0.ApplicationSkin2.Group3.Group4.Main5.instance55083" }
        engine.send<LegacyModule> { message = "LF|w" }
        engine.send<AudioSettingsRequest> { voice = 0; music = 0; sound = 0; playCombatMusic = false }
        engine.state = engine.initState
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
 * WGPSakgnD5OhMjJTFgcoADhOMIMFqNIXeEnmwCF8FngXTY79w/PeTa/muToMh6/P/fbfJzm9mk2Sq+hlP80kM8/DFlJWK8kp8tQk
 * Oj037ZmHJJC1+ub6pFq478LtVR16VhiNUDyrSzTO+P6CJJ0usdohs0O1M0l9+XG46jviT3qVKRA1Y+RZIJirR3vrbJuUpeg6duW2
 * LyCXTVL1Cps9e48rqBrMjvc31sQCn+GSFFX05KtMyip/AWvvy+U2mT1CiWacmQSNf8LCkEXsxqqW6Gw1Zu9pzeP4wsRRTNNRbw3X
 * H/QbG03uLjeBJImNxsTTU6//rDOg+p31HSr2Geg0UuGysXJc0EuWV1JJnFn6D9sq0PF7qkbwMcfmUFNsQ5xcBn7ScUMvLHZwpcCj
 * oe0o4mXqC4QlpqChFJEHrFUhZQ5P1/i7sj/692fj/jC9YMeShHtuWJ94YjzjaI1mfXuXW9AAN8ev1fLzLQQrSg5atyE5jre/nSmB
 * qoZFvFda4+4tLBJA8KRke5wsBtUB4wSOiHwlVAcMaqfZ2iQjVykz2BWj1nSvimDXecDDTyjKJHkxU/GC+qBNeaqZFZw7K3NorMWe
 * ef8nGTQj+ptUHa9ddeZ4CWysr6/4aO/XRW7RbGDZhetL6IasaDPiRtyNFKjiqh5qGKzN9E07/SqnrCTpknY=
 * */