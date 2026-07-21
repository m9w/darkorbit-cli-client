import com.darkorbit.KeepAlive
import com.darkorbit.StayinAlive
import com.github.m9w.client.GameEngine
import com.github.m9w.config.accountConfig
import com.github.m9w.context.context
import com.github.m9w.feature.annotations.Repeat
import com.github.m9w.feature.waitOnPackage

class PingModule {
    private val gameEngine: GameEngine by context
    private var sentKeepAliveTime = System.currentTimeMillis()
    private val pingList = ArrayList<Long>()
    var ping: Double by accountConfig(-1.0, false); private set

    @Repeat(15_000, true)
    private suspend fun sendKeepAlive() {
        if (gameEngine.state.isNotConnected || gameEngine.state == GameEngine.State.STOPPED) return
        waitOnPackage<StayinAlive> (timeout = 15000) {
            sentKeepAliveTime = System.currentTimeMillis()
            gameEngine.send<KeepAlive> { MouseClick = Math.random() < 0.7 }
        }
        pingList.add(System.currentTimeMillis() - sentKeepAliveTime)
    }

    @Repeat(60_000)
    private suspend fun watchdog() {
        ping = if (pingList.isEmpty()) -1.0 else pingList.average().apply { pingList.clear() }
        if (gameEngine.state == GameEngine.State.STOPPED || gameEngine.state == GameEngine.State.DISCONNECTED_TEMPORARY) return
        if (ping != -1.0) return
        gameEngine.reconnect("[Watchdog] Connection stuck", keepProxy = false)
    }

    override fun toString(): String = String.format("%.3f", ping)
}
/** @m9w/darkorbit-cli-client
 * XbDdBj5VYSD9gCFaBbcQBf0pnR/7AIoZcUWW0G2mOyNROO6busjkLnP1m71P6tSm5gdyPEYTJIg+szOksjYa5ig9izZEYQ9qPooQ
 * b79rxFlKGtWNIMWHH1cgIVoocs39QPI7YyUXUU58rKiMifnJOHRNJuJrYfo8v3ynIyy2TOn+8p8/oD/PdnSYmo5hT8Zm098S82t4
 * 3mNe5Zl1ZFxXP2axqTVPHwVJWWGLSves/uhoLVyOtkHLeSLDHYJQ0B2hMbgtiAdiR/eY9IVRFXZsGNrGFW9iXH8IA9IpZe6TzMzU
 * RtC3Sju5ocQsQesj1BFSQ/cWOxp8am4wg+3aCkaXWBIu02ddJjyboEybL4aAvnvdAUToWnW46SMcN9TYJM7uMmEVtO1eIeQm/8bQ
 * S7Kh6WRnnj0KRqAoKiSs8Ay3a8bkmhqdhGy0NKwiTh2GPEu+rGE0eI0pu42l5jvcsa3AJMhFeROvaHdW4eSJ8JUp9BDn5K9kQPzu
 * XLFa9icuGJWIUyEnskGJRuVMi7+g55mQkNwuLv1gKhcecYU5GzNHaP6Shxk8YT53cMfN/X5Ex0K++FAgmxinFkJIdJBE3aDFdtLR
 * UBaJQ70ep/5BmkLLRWeSNhya2nDZhVW96F+F++lKB2Z7DzFpfiRwXwqP487MuXK/Ni4Q1ZeQ2yizhYtJFaA=
 * */