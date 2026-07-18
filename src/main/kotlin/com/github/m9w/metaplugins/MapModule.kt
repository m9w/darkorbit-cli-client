package com.github.m9w.metaplugins

import com.darkorbit.BeaconCommand
import com.darkorbit.JumpInitiatedCommand
import com.darkorbit.ShipInitializationCommand
import com.github.m9w.feature.annotations.OnPackage
import com.github.m9w.game.entities.JumpgateImpl
import com.github.m9w.context.context
import com.github.m9w.game.Point
import com.github.m9w.game.PositionImpl.Companion.x
import com.github.m9w.game.PositionImpl.Companion.y
import com.github.m9w.game.entities.EntityImpl
import com.github.m9w.game.entities.GameMap

class MapModule {
    var map: GameMap = GameMap.UNKNOWN; private set
    var nextMap: GameMap = GameMap.UNKNOWN; private set
    var inPeaceArea: Boolean = false; private set
    var inRadiationZone: Boolean = false; private set
    var inStation: Boolean = false; private set
    var nearJumpGate: Boolean = false; private set
    private val entitiesModule: EntitiesModule by context
    val frameRect: Pair<Point, Point> get() = entitiesModule.hero.position.run { (x-1150 to y-571) to (x+1149 to y+570) }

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

    val randomPoint: Point get() = (1..<map.width).random() to (1..<map.height).random()

    fun getDisplayPoint(entity: EntityImpl): Point = frameRect.let { (start, end) -> entity.position.let { (x, y) -> ((start.x - x) / end.x.toDouble() * 1920).toInt().coerceIn(0, 1920) to (1080 - (start.y - y) / end.y.toDouble() * 1080).toInt().coerceIn(0, 1080) } }
}
