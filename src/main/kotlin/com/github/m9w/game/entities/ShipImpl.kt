package com.github.m9w.game.entities

import com.darkorbit.*
import com.github.m9w.metaplugins.EntitiesModule
import com.github.m9w.metaplugins.MapModule
import com.github.m9w.protocol.Factory
import com.github.m9w.util.NpcDefinition
import com.github.m9w.util.abortAttackRequest
import com.github.m9w.util.attackRequest
import com.github.m9w.util.selectRequest

open class ShipImpl(root: EntitiesModule, ship: ShipCreateCommand, protected val mapModule: MapModule) : EntityImpl(root, ship.userId.toLong(), ship.userName, ship.x, ship.y, !ship.cloaked) {
    val isNpc: Boolean = ship.npc
    override val diplomacy = ship.clanDiplomacy.type
    override val faction = Faction.entries[ship.factionId]
    override val clanTag: String = ship.clanTag
    override val clanId: Int = ship.clanId
    override val modifiers: MutableList<VisualModifierCommand> = ship.modifier
    val motherShip get() = root[motherShipId]
    val specialNpcType: String = ship.specialNpcType
    val typeId: String = ship.typeId
    private var motherShipId: Long = ship.motherShipId.toLong()
    var laserAttackTarget: EntityImpl? = null; private set
    var formation: Int? = null; private set
    var drones: Set<Drone> = emptySet(); private set
    val npcDefinition: NpcDefinition? get() = NpcDefinition[typeId]

    constructor(root: EntitiesModule, ship: ShipInitializationCommand, mapModule: MapModule)
            : this(root, Factory.build(ShipCreateCommand::class, Factory.getData(ship)).apply {
        clanDiplomacy.type = ClanRelationModuleType.NONE
    }, mapModule)

    override fun canInvoke() = mapModule.frameRect.let { (start, end) ->
        position.let { (x, y) -> x in start.x..end.x && y in start.y..end.y }
    }

    override fun invoke(attack: Boolean): Boolean {
        return if (canInvoke()) {
            if (root.hero.target != this) root.gameEngine.selectRequest(root.hero, this, mapModule.getDisplayPoint(this))
            if (root.hero.laserAttackTarget != this && attack) {
                root.gameEngine.attackRequest(this)
                true
            } else if (root.hero.laserAttackTarget == this && !attack) {
                root.gameEngine.abortAttackRequest()
                true
            } else false
        } else {
            root.hero.moveTo(this.position)
            false
        }
    }

    override fun update(packet: ProtocolPacket) {
        super.update(packet)
        when (packet) {
            is VisualModifierCommand -> modifiers.removeIf { it.modifier == packet.modifier }.also { if (packet.activated) modifiers.add(packet) }
            is AttackLaserRunCommand -> laserAttackTarget = root[packet.targetId]
            is AttackAbortLaserCommand -> laserAttackTarget = null
            is DroneFormationChangeCommand -> formation = packet.selectedFormationId
        }
        if (packet is LegacyModule) packet.check("0|n|d|$id|") {
            if (it.isNotEmpty()) {
                formation = it[0].toInt()
                drones = it.subList(1, it.size).map(String::toInt).chunked(4, ::Drone).toSet()
            }
        }
    }

    data class Drone(val droneType: Int, val droneLevel: Int, val designId: Int, val decorateDesignId: Int) {
        constructor(array: List<Int>) : this(array[0], array[1], array[2], array[3])
    }

    override fun toString() = super.toString() + (if(isNpc) "NPC\n" else "") +
            (if (typeId.isNotEmpty()) "Type $typeId\n" else "") +
            (if (specialNpcType.isNotEmpty()) "Special type $specialNpcType\n" else "") +
            (if (motherShip != null) "Mother ship ${motherShip?.name}\n" else "")

    @Deprecated("Internal")
    val isValid: Boolean get() = root.containsValue(this)
}
