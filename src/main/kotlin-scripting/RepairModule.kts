import com.darkorbit.KillScreenPostCommand
import com.darkorbit.KillScreenRepairRequest
import com.github.m9w.client.GameEngine
import com.github.m9w.metaplugins.AuthenticationProvider
import com.github.m9w.config.config
import com.github.m9w.context.context
import com.github.m9w.feature.annotations.OnPackage
import com.github.m9w.feature.annotations.Repeat
import com.github.m9w.feature.waitMs
import com.github.m9w.game.entities.JumpgateImpl
import com.github.m9w.metaplugins.EntitiesModule
import com.github.m9w.metaplugins.MapModule
import kotlin.collections.filter

class BasicRepairModule {
    private val entities: EntitiesModule by context
    private val engine: GameEngine by context
    private val map: MapModule by context
    private val authentication: AuthenticationProvider by context
    private val hpPercentalForRepairing: Double by config(0.20)
    private val enabled: Boolean by config(true)

    @OnPackage
    private suspend fun mapUpdate(screen: KillScreenPostCommand) {
        waitMs(1000)
        engine.send<KillScreenRepairRequest> {
            selection = screen.options[0].repairType
            requestModule.apply {
                userID = authentication.userID
                sessionID = authentication.sessionID
                instanceId = authentication.instanceId
                isMiniClient = false
            }
        }
    }

    @Repeat(1000)
    private fun autoRepair() {
        if (!enabled) return

        if ((engine.state == GameEngine.State.NORMAL || engine.state == GameEngine.State.TRAVELING)
            && entities.hero.health.health < entities.hero.health.healthMax*hpPercentalForRepairing)
            engine.state = GameEngine.State.REPAIRING

        if (engine.state == GameEngine.State.REPAIRING && !map.inPeaceArea)
            entities.get<JumpgateImpl>()
                .filter { it.designId == 1 }
                .minBy { it.distanceTo(entities.hero) }
                .takeIf { entities.hero.destination.distanceTo(it) > 100 }
                ?.let { entities.hero.moveTo(it.position ) }

        if (engine.state == GameEngine.State.REPAIRING
            && entities.hero.health.health > entities.hero.health.healthMax-100
            && entities.hero.health.shield > entities.hero.health.shieldMax-100)
            engine.state = GameEngine.State.NORMAL
    }
}
/** @m9w/darkorbit-cli-client
 * U47cZA/6bbtyAHyk3lwkanOV+OMjk+SznvZcUgEFhXLug8bDsMiX01PKEQOOdrF+qKadC3VJPByzUF0eVA+LeilwskXq79qMC8qc
 * 5vXgNHIOTWSfTacheWilqiyLrnsB/GlTczRTEAvGd8EJSDXlbeyIAAZ7TyPqaDwE/QdDOt5+zXOl/sE9M1CHnk11s5+4xD2e8GWa
 * 8BKA41kjgJ2L9GG6d91tUqX2R+tck/xBD1nhentAVzR+u6PXs+gAdAvaM3TLnIBO8vImHb7dTNhj7yUXDTobke/Gua2gcaglCFA+
 * gVwCWC7AOdHlHe3+TmFmMoqA0XQHtDvMdOhcC+Wx7BxgQtyFyL9Y3Fpx0F409KeklsSgtogvF14fCoxdYqK9J24Qe7d7cBynmzgJ
 * /8EQJXXQQnSsSp5lKU6FPi+Nrrx84dIAtgovuTLbxFTWCSBfTY+JyCrpmefsX+qs0a+tSx2mMAS0UFjLZ7F+q21Q1viTdsFdUzvh
 * xdDqyEdg97nagFYzMldDvZa0nzpKVBfqRxxHALeYhtjSXzz0MxyI395xK8EcRwm9J2ZnTQQMYr7XQ+OWzulRefrCkLMaoRfSa2j4
 * WUa/VPQxmZj8DWs7Mvyy17wgMCFC0PRCCEYGPLTl3osfdJ/CO4jfzi/AIVMq81b8CcKR40DJdwZPn22l+1E=
 * */