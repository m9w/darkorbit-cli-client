package com.github.m9w.client

import com.darkorbit.ProtocolPacket
import com.darkorbit.UIButtonTriggerRequest
import com.github.m9w.feature.Scheduler
import com.github.m9w.metaplugins.AuthenticationProvider
import com.github.m9w.client.network.NetworkLayer
import com.github.m9w.config.accountConfig
import com.github.m9w.context.context
import com.github.m9w.feature.annotations.SystemEvents
import com.github.m9w.feature.waitMs
import com.github.m9w.metaplugins.proxy.ProxyModule
import com.github.m9w.context.optionalContext
import com.github.m9w.feature.annotations.OnEvent
import com.github.m9w.feature.timePrefix
import com.github.m9w.protocol.Factory
import com.github.m9w.util.printlnErr
import java.awt.Color

class GameEngine {
    private val authentication: AuthenticationProvider by context
    private val scheduler: Scheduler by context
    private val proxy: ProxyModule? by optionalContext
    val userIdAndSid get() = authentication.run { "$userID|$sessionID" }
    var network: NetworkLayer? = null; private set
    var initState: State by accountConfig(State.IDLE)
    var state: State by accountConfig(State.NO_AUTH, false) {
        onUpdate = { scheduler.sendEvent(SystemEvents.ON_STATE_CHANGED, it.name, false) }
    }

    enum class State(val color: Color) {
        NO_AUTH(Color.darkGray), // Waiting auth event
        NOT_CONNECTED(Color.gray), // Waiting connecting to server
        CONNECTING(Color.gray), // Waiting ack server
        NO_LOGIN(Color.lightGray), // Waiting sending login data
        DESTROYED(Color.red), // When ship destroyed
        NORMAL(Color.green), // General working state
        REPAIRING(Color.magenta), // Trigger interrupt for repairing
        TRAVELING(Color.cyan), // When ship change map
        ESCAPING(Color.orange), // Trigger to find safe zone
        IDLE(Color.yellow), // Keep connection without activity
        CAPTCHA(Color.pink), // When captcha solving
        DISCONNECTED_TEMPORARY(Color.black), // Disconnected for change hangar, when exist task that restore connection
        DISCONNECTED(Color.black), // Unexpected disconnect, like close connection, system try reconnect
        STOPPED(Color.black), // Stop event trigger disconnecting, user should manually trigger reconnect
        ;
        val isNotConnected: Boolean get() = ordinal !in NORMAL.ordinal..CAPTCHA.ordinal
    }

    @OnEvent(SystemEvents.ON_STATE_CHANGED)
    private fun connect() {
        if (state != State.NOT_CONNECTED) return
        if (network?.isAlive() == true) return
        try {
            state = State.CONNECTING
            network = NetworkLayer(
                authentication.address, proxy,
                handle = scheduler::sendEvent,
                onDisconnect = {
                    if (state != State.STOPPED && state != State.DISCONNECTED_TEMPORARY && state != State.DISCONNECTED) {
                        proxy?.degradationReport()
                        state = State.DISCONNECTED
                        printlnErr("[$timePrefix] [${authentication.userID}] Disconnected. $it")
                    } else println("[$timePrefix] [${authentication.userID}] Disconnected.")
                    scheduler.sendEvent(SystemEvents.ON_DISCONNECT, "", true)
                },
            )
            scheduler.sendEvent(SystemEvents.ON_CONNECT, "", true)
        } catch (e: Exception) {
            e.printStackTrace()
            state = State.DISCONNECTED
        }
    }

    fun disconnectTemporary(reason: String) {
        state = State.DISCONNECTED_TEMPORARY
        network?.close(reason)
    }

    fun stop(reason: String) {
        proxy?.releaseProxy()
        state = State.STOPPED
        network?.close(reason)
    }

    suspend fun reconnect(reason: String, reconnectInMs: Long = 0, keepProxy: Boolean = true) {
        disconnectTemporary("$reason :: reconnecting in $reconnectInMs ms")
        if (reconnectInMs > 0) {
            if (!keepProxy) proxy?.releaseProxy()
            waitMs(reconnectInMs)
        }
        state = State.NOT_CONNECTED
    }

    inline fun <reified T : ProtocolPacket> send(noinline changes: T.() -> Unit) {
        val data = Factory.build(T::class).also { changes.invoke(it) }
        network?.send(data)
    }

    fun logout() {
        state = State.STOPPED
        send<UIButtonTriggerRequest>{ itemId = "logout" }
    }
}
