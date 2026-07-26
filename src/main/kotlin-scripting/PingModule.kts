import com.darkorbit.KeepAlive
import com.darkorbit.StayinAlive
import com.github.m9w.client.GameEngine
import com.github.m9w.config.accountConfig
import com.github.m9w.context.context
import com.github.m9w.feature.annotations.OnEvent
import com.github.m9w.feature.annotations.Repeat
import com.github.m9w.feature.annotations.SystemEvents
import com.github.m9w.feature.waitOnPackage
import com.github.m9w.util.isTimeout

class PingModule {
    private val gameEngine: GameEngine by context
    private var sentKeepAliveTime = System.currentTimeMillis()
    private val pingList = ArrayList<Long>()
    private var connectedWhen = 0L
    var ping: Double by accountConfig(-1.0, false); private set

    @Repeat(15_000, true)
    private suspend fun sendKeepAlive() {
        if (gameEngine.state.isNotConnected) return
        waitOnPackage<StayinAlive>(timeout = 15000) {
            sentKeepAliveTime = System.currentTimeMillis()
            gameEngine.send<KeepAlive> { MouseClick = Math.random() < 0.7 }
        }
        pingList.add(System.currentTimeMillis() - sentKeepAliveTime)
    }

    @OnEvent(SystemEvents.ON_CONNECT)
    private fun onConnect() {
        connectedWhen = System.currentTimeMillis()
    }

    @Repeat(60_000)
    private suspend fun watchdog() {
        if (!isTimeout(connectedWhen, sec = 30)) return
        ping = if (pingList.isEmpty()) -1.0 else pingList.average().apply { pingList.clear() }
        if (gameEngine.state == GameEngine.State.STOPPED || gameEngine.state == GameEngine.State.DISCONNECTED_TEMPORARY) return
        if (ping != -1.0) return
        gameEngine.reconnect("[Watchdog] Connection stuck", keepProxy = false)
    }

    override fun toString(): String = String.format("%.3f", ping)
}
/** @m9w/darkorbit-cli-client
 * Znd3DgLfnsWCSzrGunv+L8yGtMwKC0USTaBrIXxntgG1VoKT4Pl9XOOTW+CF6S+H4VcAKEMpKtJOwOtoQE7mmiYE2uxOzZHzwj4H
 * wTrq0GgNG31TU0aJlrIFOT4c+iyYzWHpfPpQxrhanC0k0+MIXGBIXVpNWyi5NZZlyuJzrPOXYfUoWXjSOt3zOk0u2xGVOYcroQ4t
 * BrnrJHN57m4/418VU5ipvJvHbXvKWBjSv+6tjQiD10+EDKrssKJ7dxOLwFx50EiYWvZ/uT0q6gb+2rTpF3jiFrSW160EkZXH4wCa
 * Za1LKq+K5aWk/GWY1lNgA6i7E1C1cUKuYi31yFtStk9LCWk4rIe9+kdIhtnO2Bd55eqo2w0YM0cnPY8nBXLi8ydK9Qn4L3Au9u4o
 * bkaAfelHijHjqq2uJgA7sLWnacmygbKt6mej4iVAS0sppX/vTYOCv1kaOWgzvVdljpJWyBRHLlBNZXxPej7rlnCP/3jZHsyNDRhK
 * 1pf1/GVgA2O4r4ofEJguoT/hqzpwU6l6FPBAWfjt8AfgSSz+R0dEf9vKzcr8fohJu2uUPeZhf7n9XahucA02KoL/E1LpMOOSmbGi
 * Kwr+u8rp5DfQNKxOhSItV2A3yoHqLbbrdFfz6DIcvTWk7uGJ4DP+8MSbvzcf+pn9M/cZjGwEKTGczl9zJxI=
 * */