import com.darkorbit.KeepAlive
import com.darkorbit.StayinAlive
import com.github.m9w.client.GameEngine
import com.github.m9w.config.accountConfig
import com.github.m9w.context.context
import com.github.m9w.feature.annotations.Repeat
import com.github.m9w.feature.timePrefix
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
        println("[$timePrefix] Watchdog trigger reconnect - connection stuck")
        gameEngine.reconnect(keepProxy = false)
    }

    override fun toString(): String = String.format("%.3f", ping)
}
/** @m9w/darkorbit-cli-client
 * ntFmcRRzUmNMEhGCVpJaaUja47rOXHdQxH8F41VyXScmKF0/IRoWdgzsohR3GIfBR6Mc2cW8EIjXami+hBxcfjYEHHSWV14jks1e
 * zazl2VUzXp4M3yjlsLk+KvSGLBodaaUVQHRxu+2YcM8OPpi0FhLWbIXcqbdyK0wQLOsIej4c3dE4/ZAV21Vzsc+vyb9gH9f08G+t
 * bKGu1mqZcADQV7rh1GFcn0dgRHZX22fzUxa8xWhXk3/a4aKwKqu+yqmq3H5SQNdf+Yk2upkpck4NL8sYhJH2HMO829nCqB1WHb/X
 * Y6kSwcFEb+vvkvRLlWjdN17QR//qmALWPj+qnbvNQhlRYGvOcr+Y2Jnf35wf3ZSXuw3/YextOVyGuLFS65QjU13iDXDn0SrjB813
 * 1eUXCARlBLYxNbqgL8Og8tWttx4YWZj9iXNQAFSfs+POilAGid94/gbu4GDB/LJ1C992onwqqzmglQ7lcwrFI5XCOPQGZ2UwTt7L
 * CS02H5XyWO36WhK68iiHOKk86FXXyULbsM3Dz9WioNaAILuYh8qlbL9fxyMPK8XZ3Tm47eo9TgSjbpMVZl5ppjcKH4x1Ey4kLbED
 * 5dBeEfjqPV9S/Ojl5SDeVae1wqq0UnODQV7kNfeoA0Zd8JU8/ATF1gXw3EtO7OeTWDVmvZYspii2i1gD55k=
 * */