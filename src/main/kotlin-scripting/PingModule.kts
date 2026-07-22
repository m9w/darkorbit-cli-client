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
        try {
            waitOnPackage<StayinAlive>(timeout = 15000) {
                sentKeepAliveTime = System.currentTimeMillis()
                gameEngine.send<KeepAlive> { MouseClick = Math.random() < 0.7 }
            }
        } catch (e: Exception) {
            throw RuntimeException(e)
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
 * Rr4IfFuMbeErQDN50TzINygyh2syiJPfEqLnkGnO5OPwr1NipRHzdz//YrkTvwe04eIdNu2oEIUl7aCeazwrq9SA0LNUWZwat+ev
 * GeAJLQlNJjF6D/wamyY+420Y5bKtRtxqWW5UCBbXcBeRlIHReDH2EcAM6+vmz15HYSPwD+jIABLr9+MO88r8BOPvhWP7bFPcty8G
 * OKXdMgY30++JAzVMm9svx+UD2a3RyGwnydi84nTipgS0Mff5Ss26Cea04AAZS+6r2Pnql8zEtrFVhQzH62ydRnv+lLkAidTgA1j/
 * PrlktAgvti86/zUy0FPs85xlIsdRPKFNUbo3nJdirQXphS/Cwkwio4c8TgyNtYzVNWa5n9Jr+e/TuUywRXlIfKnq0YTN/yuzcOLU
 * thrENPd0Hn9An8jaPf5nl3Ejy4+lRGNeELh2P2rhfWVfY6rahagbZwdk1s/lmuwiymWy6tDNRfPfhkHQxEl5txrpWlhi//9F/RLb
 * ormmDRGidVYinVBDbcakyjLetDsEDOUgTXLHdhbT4Sp+le1wCeGPN3rZ86J9soaW89WW4/0oVe3ja8U/GyjBKDOs/P4CUFXevouE
 * HCWW+8pjzG0kL98cmNVJ9kUAqhs5h8eFT9qUzBxnjnGgFTglbe4U7LrP98zFD1hox9VoRrmw+h+nscmDcrE=
 * */