package com.github.m9w.game.entities

import com.darkorbit.*
import com.github.m9w.util.changeConfig
import com.github.m9w.metaplugins.EntitiesModule
import com.github.m9w.game.Point
import com.github.m9w.metaplugins.MapModule
import com.github.m9w.metaplugins.MoveModule
import com.github.m9w.metaplugins.SlotBar
import com.github.m9w.util.setPetActive
import java.util.Collections

class HeroShip(root: EntitiesModule, ship: ShipInitializationCommand, private val moveModule: MoveModule, mapModule: MapModule) : ShipImpl(root, ship, mapModule) {
    private val cargoOres = listOf(OreType.PROMETIUM, OreType.ENDURIUM, OreType.TERBIUM, OreType.PROMETID, OreType.DURANIUM, OreType.PROMERIUM, OreType.SEPROM, OreType.PALLADIUM, OreType.OSMIUM)
    var cargoSpaceMax: Int = ship.cargoSpaceMax; private set
    var cargo: Int = cargoSpaceMax - ship.cargoSpace; private set
    var premium: Boolean = ship.premium; private set
    var experiencePoints: Long = ship.ep; private set
    var honourPoints: Long = ship.honourPoints; private set
    var credits: Long = ship.credits; private set
    var uridium: Long = ship.uridium; private set
    var level: Int = ship.level; private set
    var jackpot: Float = ship.jackpot; private set
    var speed: Int = ship.speed; private set
    var jumpCupons: Int = 0; private set
    var shipConfig: Int = 1; set(value) { if (value in 1..2 && value != field) root.gameEngine.changeConfig(value) else if (value in -2..-1) field = -value }
    var target: EntityImpl? = null; set(value) { field = value; lastTarget = value }
    var lastTarget: EntityImpl? = null; private set
    var pet: HeroPet? = null
    private val mutableBootyKeys: MutableMap<String, Long> = HashMap()
    val bootyKeys: Map<String, Long> = Collections.unmodifiableMap(mutableBootyKeys)

    init { update(ship) }

    override fun update(packet: ProtocolPacket) {
        super.update(packet)
        when(packet) {
            is AttributeShipSpeedUpdateCommand -> speed = packet.newSpeed
            is UpdateCargoSpaceCommand -> cargoSpaceMax = packet.cargoSpaceMax
            is AccountStatusChangeCommand -> premium = packet.premium
            is AttributeLevelUpUpdateCommand -> level = packet.level
            is AttributeCreditsUpdateCommand -> { credits = packet.credits.toLong(); uridium = packet.uridium.toLong(); jackpot = packet.jackpot}
            is AttributeOreCountUpdateCommand -> { cargo = packet.oreCountList.filter { cargoOres.contains(it.oreType.typeValue) }.sumOf { it.count.toInt() } }
            is ShipDeselectionCommand -> { target = null }
            is LegacyModule -> {
                packet.check("0|A|C|") { credits = it[0].toLong(); uridium = it[1].toLong() }
                packet.check("0|A|") { it[1].toLongOrNull()?.apply { mutableBootyKeys[it[0]] = this } }
                packet.check("0|LM|ST|EP|") { experiencePoints = it[1].toLong() }
                packet.check("0|LM|ST|HON|") { honourPoints = it[1].toLong() }
                packet.check("0|LM|ST|CRE|") { credits = it[1].toLong() }
                packet.check("0|LM|ST|URI|") { uridium = it[1].toLong() }
                packet.check("0|A|JV|") { jumpCupons = it[0].toInt() }
                packet.check("0|S|CFG|") { shipConfig = -it[0].toInt() }
            }
        }
    }

    fun moveTo(destination: Point = Int.MIN_VALUE to Int.MIN_VALUE, block: (Point) -> Unit = {}) = moveModule.moveTo(destination, block) { moveTo(it, speed) }

    fun moveRandom(block: (Point) -> Unit = {}) = moveTo(Int.MAX_VALUE to Int.MAX_VALUE, block)

    override fun stopMoving() = moveModule.stop()

    override fun destinationTimeUpdateHandler(time: Int) = moveModule.destinationTimeUpdateEvent(time)

    fun enablePet() = root.gameEngine.setPetActive(true)

    private fun SlotBar.findInCategory(category: String, block: SlotBar.Slot.()-> Boolean): SlotBar.Slot? {
        return this.allSlots.values.firstOrNull { it.category == category && it.block() }
    }

    override fun toString() = super.toString() + "Credits $credits URI $uridium\n" +
            "Cargo $cargo/$cargoSpaceMax\n" +
            "Config $shipConfig\n" +
            "State ${root.gameEngine.state}\n" +
            ("In peace area\n".takeIf { mapModule.inPeaceArea } ?: "") +
            ("In radiation zone\n".takeIf { mapModule.inRadiationZone } ?: "") +
            ("In station\n".takeIf { mapModule.inStation }  ?: "") +
            ("Near jump gate\n".takeIf { mapModule.nearJumpGate } ?: "") +
            ("AMMO: ${root.slots.findInCategory("lasers") { selected }}\n") +
            ("Rocket: ${root.slots.findInCategory("rockets") { selected }}\n") +
            ("Formation: ${root.slots.findInCategory("drone_formations") { selected }}\n") +
            if (pet != null) " \nPET:\n$pet\n" else ""
}
