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
            waitOnPackage<VersionCommand>(timeout = 7000) {
                engine.send<VersionRequest> { version = ProtocolParser.getVersion() }
            }
        } catch (e: Exception) {
            proxy?.degradationReport()
            engine.reconnect("[LoginModule] Version timeout", 1000, false)
            return
        }

        if (versionCommand.equal) {
            println("[$timePrefix] [${authentication.userID}] [LoginModule] Version OK. Send login...")
            val status = try {
                gameLogin()
            } catch (e: InterruptedIOException) {
                if (GameEngine.State.CONNECTING != engine.state && engine.network?.isAlive() == true) return
                proxy?.degradationReport()
                println("[$timePrefix] [${authentication.userID}] [LoginModule] $e")
                engine.reconnect("[LoginModule] Login timeout", 5000, false)
            }
            if (status == LoginResponseStatus.Success) println("[$timePrefix] [${authentication.userID}] [LoginModule] Login pass. Waiting init")
            if (unsuccessfulLoginCount > 0) println("Connection error: $status")
        } else {
            engine.disconnectTemporary("Wrong packet version")
            println("[$timePrefix] [${authentication.userID}] [LoginModule] Close, server expected ${versionCommand.version}, client is ${ProtocolParser.getVersion()}")
            ProtocolParser.reload()
            println("[$timePrefix] [${authentication.userID}] [LoginModule] Protocol updated to latest version ${ProtocolParser.getVersion()}")
            engine.state = GameEngine.State.NOT_CONNECTED
        }
    }

    private suspend fun gameLogin(delayBefore: Long = 0): LoginResponseStatus {
        scheduler.cancelWaitMs("LoginModule_gameLogin")
        delayBefore.takeIf { it > 0 }?.let { waitMs(it, "LoginModule_gameLogin") }
        val loginResponse =
            waitOnPackage<LoginResponse>(timeout = 15000) {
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
            LoginResponseStatus.InvalidSessionId -> engine.reconnect("[LoginModule] InvalidSessionId")
            LoginResponseStatus.InvalidData -> return gameLogin(1000)
            LoginResponseStatus.IPRestricted -> { proxy?.ipRestricted(); engine.reconnect("[LoginModule] IPRestricted", keepProxy = false) }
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
 * M8Y8pLxb30bTCM5cstVJOUcEP54wqzzEnQcZtKPlUx4majwlWs/Zcheqj4ivCcIqPfoW8OnBfyZAmNNMT0NHPv0ckW3jynDywPEh
 * xaZrekumgwgX24HbpQJoP+/6uJiwtT8eJIVXalg2tnb8x2ZaMKhKadXNm/jEmdd7IIbKp7Dp54y5MuupTnrYiiGjsRJ62UwwI9jP
 * gk5F64sPzlGgpyQBuKp+R2/Qg1NVSylC6LwliSRzeU7/C6ZlgHkzdYJMCEjDsyQ0g47x+3F5nKF9dfhPRZtzLecv4L845OR8cgv3
 * hKvyP1Xez3cgTx/fK0GdH7F4GxUEDQB+N4MEUBY2Elw2xJnv+o7jmRh0nHBz6pgBS6siMvuqjdGlh8rfXj1/gt7Gzhp2batbvi9f
 * pEUZ7amkHoQvLU2zUM7rFt0Z7R3p5tQD3yDhO4mBdSzVO+nHD/77bkJxrdbnNgEpoEb//ZrmtriClcibDogQUYGScqVRQh3H44hT
 * eNtK6aCJy4yjKIZC3JXE5OD9lKFHc90owUkJNTkmnUkvPrYEapT0YcePmxvwukW0Ge9FQhV1VmSVzetz2n6BeeT4tlElezQ82H7e
 * 2hF6o8G4kklgxN4ldmgxLhKXNCLZs+GLI2v3dYIBGl3OLgaLqi5HTaaucQ7LaFCRtvvHrwp8Y7YX8YS8kzg=
 * */