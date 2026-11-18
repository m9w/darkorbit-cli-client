package com.github.m9w.metaplugins

import com.darkorbit.BeaconCommand
import com.darkorbit.JumpInitiatedCommand
import com.darkorbit.ShipInitializationCommand
import com.github.m9w.config.config
import com.github.m9w.feature.annotations.OnPackage
import com.github.m9w.game.entities.JumpgateImpl
import com.github.m9w.context.context
import com.github.m9w.game.Point
import com.github.m9w.game.PositionImpl.Companion.x
import com.github.m9w.game.PositionImpl.Companion.y
import com.github.m9w.game.entities.EntityImpl
import com.github.m9w.game.entities.GameMap
import com.github.m9w.util.isTimeout
import java.util.TreeMap
import kotlin.math.max
import kotlin.math.min
import kotlin.random.Random

class MapModule {
    var map: GameMap = GameMap.UNKNOWN; private set
    var nextMap: GameMap = GameMap.UNKNOWN; private set
    var inPeaceArea: Boolean = false; private set
    var inRadiationZone: Boolean = false; private set
    var inStation: Boolean = false; private set
    var nearJumpGate: Boolean = false; private set
    private val entitiesModule: EntitiesModule by context
    val frameRect: Pair<Point, Point> get() = entitiesModule.heroOrNull?.position?.run { (x - 1150 to y - 571) to (x + 1149 to y + 570) } ?: ((0 to 0) to (0 to 0))
    val preferredZones: MutableMap<String, Set<String>> by config(mutableMapOf())
    private var areas: TreeMap<Long, Location> = TreeMap()
    private var hash = 0
    private var totalArea = 0L
    private var lastCheck = 0L

    private fun rebuild() {
        if (!isTimeout(lastCheck, sec = 5)) return
        lastCheck = System.currentTimeMillis()
        val mapConf = preferredZones[map.name] ?: emptySet()
        val confHash = mapConf.hashCode()
        if (confHash == hash) return
        hash = confHash

        val rects = mapConf.map(::Location).filter { it.area > 0L }
        if (rects.isEmpty()) {
            areas.clear()
            totalArea = 0L
            return
        }

        val events = ArrayList<Location>(rects.size * 2)
        for (r in rects) {
            events.add(Location(r.start.x to 1, r.start.y to r.end.y))
            events.add(Location(r.end.x to -1, r.start.y to r.end.y))
        }
        events.sort()

        val nonOverlappingRects = mutableListOf<Location>()

        val activeY = TreeMap<Pair<Int, Int>, Int> { a, b -> if (a.first != b.first) a.first.compareTo(b.first) else a.second.compareTo(b.second) }
        var lastX = events[0].start.x

        for (i in events.indices) {
            val event = events[i]
            val currentX = event.start.x
            if (currentX > lastX && activeY.isNotEmpty()) {
                var currentStart = -1
                var currentEnd = -1
                for ((start, end) in activeY.keys) {
                    if (currentStart == -1) {
                        currentStart = start
                        currentEnd = end
                    } else if (start <= currentEnd) {
                        if (end > currentEnd) currentEnd = end
                    } else {
                        if (currentStart != currentEnd) nonOverlappingRects.add(Location(lastX to currentStart, currentX to currentEnd))
                        currentStart = start
                        currentEnd = end
                    }
                }

                if (currentStart != currentEnd) nonOverlappingRects.add(Location(lastX to currentStart, currentX to currentEnd))
            }
            val intervalKey = event.end
            if (event.start.y == 1) {
                activeY[intervalKey] = (activeY[intervalKey] ?: 0) + 1
            } else {
                val count = activeY[intervalKey] ?: 0
                if (count <= 1) activeY.remove(intervalKey)
                else activeY[intervalKey] = count - 1
            }
            lastX = currentX
        }
        var currentSum = 0L
        areas.clear()
        nonOverlappingRects.filter { it.area > 0L }
            .forEach { location ->
                areas[currentSum] = location
                currentSum += location.area
            }
        totalArea = currentSum
    }

    @OnPackage
    private fun onShipInit(init: ShipInitializationCommand) {
        map = GameMap[init.mapId]
        nextMap = GameMap.UNKNOWN
    }

    @OnPackage
    private fun onJump(jump: JumpInitiatedCommand) {
        nextMap = GameMap[jump.mapId]
    }

    @OnPackage
    private fun onBeacon(beacon: BeaconCommand) {
        inPeaceArea = beacon.inPeaceArea
        inRadiationZone = beacon.inRadiationZone
        inStation = beacon.inStation
        nearJumpGate = beacon.nearJumpGate
    }

    fun nextPortal(to: GameMap): JumpgateImpl? {
        TODO()
    }

    val randomPoint: Point get() {
        rebuild()
        if (areas.isEmpty() || totalArea == 0L) return (1..<map.width).random() to (1..<map.height).random()
        val targetArea = Random.nextLong(0, totalArea )
        val rect = areas.floorEntry(targetArea).value
        val randomX = Random.nextInt(rect.start.x-50, rect.end.x+50)
        val randomY = Random.nextInt(rect.start.y-50, rect.end.y+50)
        return randomX to randomY
    }

    fun getDisplayPoint(entity: EntityImpl): Point = frameRect.let { (start, end) -> entity.position.let { (x, y) -> ((start.x - x) / end.x.toDouble() * 1920).toInt().coerceIn(0, 1920) to (1080 - (start.y - y) / end.y.toDouble() * 1080).toInt().coerceIn(0, 1080) } }
}

private data class Location(val start: Point, val end: Point) : Comparable<Location> {
    constructor(data: String) : this (data.split("->"))
    private constructor(s: List<Int>, e: List<Int>) : this(min(s[0], e[0]) to min(s[1], e[1]), max(s[0], e[0]) to max(s[1], e[1]))
    private constructor(data: List<String>) : this(data[0].split("x").let { listOf(it[0].toInt()*100, it[1].toInt()*100) }, data[1].split("x").let { listOf(it[0].toInt()*100, it[1].toInt()*100) } )
    val area: Long = (end.x - start.x).toLong() * (end.y - start.y).toLong()
    override fun compareTo(other: Location): Int {
        if (this.start.x != other.start.x) return this.start.x.compareTo(other.start.x)
        if (this.start.y != other.start.y) return this.start.y.compareTo(other.start.y)
        if (this.end.x != other.end.x) return this.end.x.compareTo(other.end.x)
        return this.end.y.compareTo(other.end.y)
    }
    override fun toString(): String = "${start.x/100}x${start.y/100}->${end.x}x${end.y/100}"
}