import com.darkorbit.*
import com.github.m9w.client.GameEngine
import com.github.m9w.context.context
import com.github.m9w.context.optionalContext
import com.github.m9w.feature.Scheduler
import com.github.m9w.feature.annotations.OnEvent
import com.github.m9w.feature.annotations.OnPackage
import com.github.m9w.feature.annotations.SystemEvents
import com.github.m9w.feature.waitMs
import com.github.m9w.feature.waitOnPackage
import com.github.m9w.metaplugins.AuthenticationProvider
import com.github.m9w.metaplugins.proxy.ProxyModule
import com.github.m9w.protocol.ProtocolParser
import java.io.InterruptedIOException

@Suppress("unused")
class LoginModule {
    private var unsuccessfulLoginCount = 0

    private val scheduler: Scheduler by context
    private val engine: GameEngine by context
    private val authentication: AuthenticationProvider by context
    private val proxy: ProxyModule? by optionalContext

    @OnEvent(SystemEvents.ON_CONNECT)
    suspend fun onConnect(body: String) {
        if (GameEngine.State.CONNECTING != engine.state) return
        engine.state = GameEngine.State.NO_LOGIN
        val versionCommand = waitOnPackage<VersionCommand> {
            engine.send<VersionRequest> { version = ProtocolParser.getVersion() }
        }
        if (versionCommand.equal) {
            val status = try {
                gameLogin()
            } catch (e: InterruptedIOException) {
                proxy?.degradationReport()
                engine.reconnect(5000, false)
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
        val loginResponse = waitOnPackage<LoginResponse>(timeout = 10000) {
            engine.send<LoginRequest> {
                userID = authentication.userID
                sessionID = authentication.sessionID
                instanceId = authentication.instanceId
                isMiniClient = true
            }
        }
        unsuccessfulLoginCount++
        when (loginResponse.status) {
            LoginResponseStatus.Success -> unsuccessfulLoginCount = 0
            LoginResponseStatus.ShipIsDestroyed -> engine.state = GameEngine.State.DESTROYED
            LoginResponseStatus.Error,
            LoginResponseStatus.ShuttingDown,
            LoginResponseStatus.WrongServer,
            LoginResponseStatus.PlayerIsLoggedOut,
            LoginResponseStatus.InvalidSessionId -> engine.reconnect()
            LoginResponseStatus.InvalidData -> return gameLogin(1000)
            LoginResponseStatus.IPRestricted -> { proxy?.ipRestricted(); engine.reconnect(keepProxy = false) }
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
    private suspend fun onDisconnect(body: String) {
        if (engine.state != GameEngine.State.DISCONNECTED) return
        if (unsuccessfulLoginCount in 5..10) {
            println("Unsuccessful attempts > 5, wait 10 sec to next connect")
            waitMs(10000)
        } else if (unsuccessfulLoginCount > 10) {
            println("Unsuccessful attempts > 10, wait 60 sec to next connect")
            waitMs(60000)
        }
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
        engine.reconnect(l.delayInMillis.toLong())
    }
}
/** @m9w/darkorbit-cli-client
 * nnwt2FZ5QyukGwvn5IZkuLJHfDMF4gcq39w28YS9zjD77AChwBhimAeDndA/c9xaCBfNjVAmrxLgu6IIUM1wLExU+ph5ska92j65
 * h5qthnHiqryXooU7N6XnY5AAIfhYGoSqsY1hD22kI5dCj8Db+SjHXqkBhehATun5SoaX8nnXBW6rVntKzjsFf+1kDW5AFic7EehQ
 * xIm6FdX7IfcnsvpuPE/97GZ6RjVanNwIrEY+GVQygDYXSCWVdaQ7Sa8acUXUGaBmcCRW6fQdt/i3fmExNG7gzjNME+K13DmYjlgR
 * 8XRMy1+UPtnC6LR+ynNLrF6SXg+mT4YYSA8w+gRAeae8lCmKWjt1+2yyhRHaw48XE4c6xbl8GCuySh05yW+PbSdSwK+LaUtT+R1t
 * MjAej5cBebu34fKEnYLE8+4Xk3JHln2yIs4f59TPSI/zNqG/xgWEHGE1k6JQPRHDoU4XIhBcvTVfJhtYG2zYh0V1jXycOZDKPxds
 * 2XaJGy3c2ilLXkG3RXlMmPehbYPr0RKqPo2EiGuk4ezNjWgFXu+9XcOBgapA/KVC2BpmEl776vj94kgPaIGDVesgeCnHJMP5mDg1
 * YkNswx+0Q0UJWzG+VhiEVP4e0AeFf+7lt2IDTF0Wr5PEdxwyDxdEMDH6+kCt0pzUW44jYdAJ73ktdS0qji4=
 * */