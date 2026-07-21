import com.darkorbit.KillScreenPostCommand
import com.darkorbit.KillScreenRepairRequest
import com.github.m9w.client.GameEngine
import com.github.m9w.metaplugins.AuthenticationProvider
import com.github.m9w.config.config
import com.github.m9w.context.context
import com.github.m9w.feature.annotations.OnPackage
import com.github.m9w.feature.annotations.Repeat
import com.github.m9w.feature.timePrefix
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
        println("[$timePrefix] ${authentication.userID} :: Ship destroyed ${screen.cause.cause} ${screen.killerName}")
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
 * EBkwon2dXzJ3US+uTcjkv4lflM0WJmoq4kU+WON06VbiKPOYA9QVSqAXbWFH6HzsG9U1kOfZzppp+08Fy1au4oU/hnVEyojHg/O1
 * wVnhcdrYieIwHpcpFaWQuPTRwLpXIq2+rIyCF9rrWf2iTmTQ0HA217mg0iCpkTXXWBS98r18SHwovxsLpT38W0xgQpPU8pYRcJL+
 * nYQnKVK7kq+YtVLg0EDj2sn5tcfd3mDHaTnxB4TlYU4dnm9EFU9wf8bB7sBt5arhP0YBz7lrvXne3dvMiIE2dgK70KzzM+HVkuWg
 * hhYSkD7TmyvfOHuwg7q7dl8sFhq8xkBlw/Aw+C/hMQrBYuK6DYyDdf1aexauNA/VEhi3O9rrzwsekf66fjbzamTDESHAj3JGA7tW
 * +6ToCIUG5gLoWj7qQ9gTpUduhAuQLRHCl6FJxEEqrqBEdMNf6c2fHMKXUYEgBEEHgB3YcYfONJ8APQ5SuRU+/2k+4xFBEJCf+gP7
 * 7uthxuzzlxMZ/GWbjwyepAkhUPoku8oOaOLgbyiZ57JIWLmUbWJg6wgvv+8PtoG6zXthBGQWafJTRQ8WN85cwC1PJ2Jc/F9yAPar
 * ovXzzJLP2KW+VULOjntGDkCkLO0+hTtsImhoueO2ZYGbJ72uzDEuDklYiin2EcRz/jpaCnWdc+AqlkzpPiU=
 * */