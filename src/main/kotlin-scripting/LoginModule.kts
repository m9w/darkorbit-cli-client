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
        val versionCommand = try {
            waitOnPackage<VersionCommand>(timeout = 14000) {
                engine.send<VersionRequest> { version = ProtocolParser.getVersion() }
            }
        } catch (e: Exception) {
            throw RuntimeException(e)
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
        val loginResponse = try {
            waitOnPackage<LoginResponse>(timeout = 15000) {
                engine.send<LoginRequest> {
                    userID = authentication.userID
                    sessionID = authentication.sessionID
                    instanceId = authentication.instanceId
                    isMiniClient = true
                }
            }
        } catch (e: Exception) {
            throw RuntimeException(e)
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
 * FMkgovs+xd4fr356B4hGgIlgz9MEtamq+oFtYsedV+63PZY8BifAhd3HPmmDmTUBqqNjMkH0mhzkQKAdSGu/chXoYbhopkIkgpYD
 * 5kRmHUUDWazaSMLL7jWoMgk7DoCuOdD0izdwNnBDM41/zLqBzzbQBtMzcgDN3nxxjzF6PTbpbpF4uakgDqTv1H6L/j2hcVjOlwzC
 * 982WEh/4uIfUAW7YDGWE6/ao4XD6nS/n87aiSCHrkoGDxetqySkPcmJ7jy9ovAEqtfUavSe7XB3KA2cbGCw89m5U/6GrbdMOk6sV
 * CwGV8H88GPCFI6eGY27slnnJIH19QzaXHRSGCS49BEjcrTabUPnhWn4tXxK9QYjOEesGOKSVNh+hmBk6lmeyWLjCUXtdilmRzfbO
 * Uglc+apKaI+rJQlyY88mHcarDY2N5wHdHKpu5Ugn1qKouBdacdhBOPGMGVo1SWfhih+/yig+st41Ra3nNknf4H6pq1VW5JS5Buv8
 * y66W+X9lkeP1XtczCE321EkFrgx4gdmTFonYhypkQPeTAf+5qrOAHb2VjP6nJ5ygAdvmg/snpTUtfG28ZBicnRVrjLqhe7TwRtWo
 * 9t5OzymXm4zOia5WMa720tRl/8eOtEj4NH5xfXsiUdl5sK9KKqx88jT01pN32oMiNY+AwYT0bVPyskqjfUU=
 * */