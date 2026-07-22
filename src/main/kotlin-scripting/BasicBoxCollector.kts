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
        entities.heroOrNull?.let { hero ->
            val moving = hero.isMoving
            calcBest()
            if (moving && best == null) hero.continueMove()
        }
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
 * Meio2eAyNQod9yUjUj4E+XVcH6XADdBb9YfJbKUElhzTH+3Mh0nDjC1wYJ0bIGyWm7vYaDZWBRAPNa6gBFG9cv/Baoui3uhx+RFo
 * 1iuKttLbY75qQudtXgKFaJqMRWY1KQ/wWPaWm1BgaZ81CkPCngXjiI/1yPxK6ju+jNDg4kOAOD2PkZcEFLehQ0uYwDeBPEpuUfAZ
 * kIlUVP35a6byRT1iLOG5HJC3D2eVHa0IoQmtWdvksUiNkcjsmHb71AlojDWojXzkSPfmKmWw1ZcGrdvtA459eaLOKLnxONJ5h9dG
 * otZxBp+i00K+OhIAdjpXEbFsqenzrxMeQ0sZS47sp/HTOAFBEqR4d4MpGjGK+BTjWKcJwK2ObCtKeKHDsAdoonff87BI+l4ylqUE
 * uYkrQUDpHeBtLGr3ZLAy59zmAm9y6cpvnpQ8yWrGNZrEg6gfB9BkGjNw1tDs6C6g97YgTGwGx4NEShajtwzhJFYo+Mve5+CndkaB
 * X2uaqZPfEZI+Hp+hNWT6wKcJbiToX/S1vNJVAIGh4JqsqI1K8RJsKVRzBbkve3NeOsVBE70bdFnkmKRXGDGTi1bCTL/TvNkZNY3i
 * aJ4NYvXaw1v5rhpGh5WVYZK0to0xqPdI3P5bXqUyXXtwVADERuZyabkfE83vXTEZYffSS6Gppmo7hVZNOGM=
 * */