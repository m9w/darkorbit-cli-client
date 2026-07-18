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
 * k0Pay8mUoNv7uHnhcaqTh4aUURhIiVOewUonFfPNAeJRVmfjOyd2y0FQ0aDJFbNXaPBAIXhhl5GTnyYhJIfKMtRSPTA6o+Q5AsmM
 * rWdwBwkokUslGHjMUsuCsOphMAAj3ZUDPLV60EBdzHqp+fZqm0e7AMo56X8XOByTflqJAe2TG3hI6W6K6VPaH1ToyiBLTd5yTOQG
 * OlDDFKHuXgpS/4qcT6cMx3+sOXthEV0qcXoAoL/7AdmsjyITWpzb2VKWJLeX43fCZrB5SyI2+DQ3CF0QFPXyCLwfDncjIYofOPja
 * QgSMNKkGgyPBAGHsxFcL0uh13/IrVTiH+D33wH2oo8/EoyaXS2SQir7QEMlIkgqpB1/NTBnAi4a7lTectMeGKiPzO7qqGL4QzYFw
 * g3O3d9b4WYdyR4y+rzXQ1z6tFzwWMvnmTELRurxvLJjyXxNw2eJ05TDPxjKPEvDioEkdeaR7phR9B3pVTqqMIy6XdpRTb24MyRSM
 * p+NCEpU2DEXJlGh1KZgBDr0DRQet1/Ot8eUqzYwRRAJxTcxUhXkQ3tgceZMpWWPo/GPq0CaoTLEQZ98Zf/bq077GNTS0gZVgVWdk
 * hChL/ETp/gSTXhn18nosiKxNDjVNyGJM540Gduq9SUG+pVlMttMnV5g5f81naLFOS/5vEaS7AT496g5MbHY=
 * */