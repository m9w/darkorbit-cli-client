import com.darkorbit.*
import com.github.m9w.client.GameEngine
import com.github.m9w.util.collectRequest
import com.github.m9w.config.config
import com.github.m9w.context.context
import com.github.m9w.feature.annotations.OnPackage
import com.github.m9w.feature.annotations.Repeat
import com.github.m9w.metaplugins.EntitiesModule
import com.github.m9w.game.Point
import com.github.m9w.game.PositionImpl.Companion.distanceTo
import com.github.m9w.game.entities.BoxImpl
import com.github.m9w.game.entities.BoxImpl.Companion.name
import com.github.m9w.game.entities.HeroShip
import io.ktor.util.date.getTimeMillis
import java.util.concurrent.ConcurrentHashMap

class BasicBoxCollector {
    val targetNames by config(mutableSetOf("BONUS_BOX"))

    private val entities: EntitiesModule by context
    private val engine: GameEngine by context
    private val targets: MutableMap<String, AddBoxCommand> = ConcurrentHashMap()
    private var best: AddBoxCommand? = null
    private var lastCollect = 0L
    private var timeout = 0L
    private var place: Point = -100 to -100

    @OnPackage
    private fun onHeroInit(init: ShipInitializationCommand) { targets.clear(); best = null }

    @OnPackage
    private fun boxCreate(event: AddBoxCommand) {
        if (!bugged.contains(event.hash) && targetNames.contains(event.name)) {
            targets[event.hash] = event
            calcBest()
        }
    }

    @OnPackage
    private fun boxRemove(event: RemoveCollectableCommand) { if (event.collected) removeHash(event.hash) }

    @Repeat(1000)
    private fun calcBest() {
        if (engine.state != GameEngine.State.NORMAL) return
        val h = best?.hash
        best = targets.values.minByOrNull { entities.hero.position.distanceTo(it.point) }
        if (best?.hash != h) lastCollect = 0
        if (best == null && !entities.hero.isMoving) entities.hero.continueMove()
        val best = best ?: return
        if (entities.hero.position.distanceTo(best.point) < 400) {
            if (place != best.point) {
                timeout = getTimeMillis()
                place = best.point
            } else if (timeout + 30*1000 < getTimeMillis()) {
                timeout = getTimeMillis()
                place = -100 to -100
                bug(best.hash)
                removeHash(best.hash)
            }

            if (lastCollect + 750 < getTimeMillis()) {
                collect(best)
                if (!entities.hero.isMoving)
                    entities.hero.moveTo(best.point) { collect(best) }
            }
        } else entities.hero.moveTo(best.point) { collect(best) }
    }

    @Repeat(333000) fun bugCleanup() = cleanup()

    private fun collect(box: AddBoxCommand) {
        entities[box.hash.toLong(36)+Int.MAX_VALUE]?.also {
            engine.collectRequest(entities.hero, it as BoxImpl)
            lastCollect = getTimeMillis()
            calcBest()
        } ?: removeHash(box.hash)
    }

    private fun removeHash(hash: String) {
        targets.remove(hash)
        val moving = entities.hero.isMoving
        calcBest()
        if (moving && best == null) entities.hero.continueMove()
    }

    private fun HeroShip.continueMove() = moveRandom { calcBest() }

    companion object {
        private val AddBoxCommand.point: Point get() = x to y
        private val bugged = ConcurrentHashMap<String, Long>()
        private fun bug(hash: String) = bugged.put(hash, getTimeMillis())
        private var lastCheck = 0L
        private fun cleanup() {
            if (lastCheck + 5*60*1000 > getTimeMillis()) return
            bugged.entries.removeIf { it.value + 30*60*1000 < getTimeMillis() }
            lastCheck = getTimeMillis()
        }
    }
}
/** @m9w/darkorbit-cli-client
 * ZFGrI0aeZ3Bu4f+e6NZxveXge8F+4mxfYoKV5Wo4WgwNa6Ocu4nk5zYI8ZChLJ4zmtI7Altadp0oj+12kC20J2ZnC3RhVDKIzgz8
 * AXYjURFhlAts7Gg4aqIWAvejYn69PftXfmGa5//4DHybeTmOI1ry9IVq8HeNbWaL8+8FOh2mIGG3ZqZiUOAfoIoi1DJlViH8o3Gm
 * AkgX8uQX5sn+ASgFeiNcsAIbElMKErNyIvI7zDt89Ixy01Nj52cGwnPaMQmVL/9fTyLr5vDEqLzOdRyL/leX2RIhtOl0V+em0z0L
 * ci42oS2hNEWE2kIc9SdGiRZzPIv7YYkAlHLZn3FDp58My2r7sRzw3bPjwFGAKa2Ez8lZlPT1bwFRParBoaTLt4yUjebMJBE4h0z6
 * hVyVFPN3/eUkC4NTGMLAcYK84OvCaoVRZ8MS435pbAGTmi7tJ7shR3XI7tNBlUmQ1+v9hkSm64PbGjzTDehhJIuY4yudUEadhweG
 * wyK/ZcRj05uzXYVh8AxRS3h8+TclvxuxRYRoe3icmsLOFiFRBZTJ45B9TowxwEyqaXDdeXeSIDUZtzHbCYqGHmnEiglTm2koOCsN
 * oC4EWJIJvI2Mv80zPR1zzndxFFDDQKANs03BuJQoCtDlvzEB0wY5B/2PlovAW18nswU8uK38I4j3vyrqHJk=
 * */