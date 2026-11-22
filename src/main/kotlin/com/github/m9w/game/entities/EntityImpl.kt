package com.github.m9w.game.entities

import com.darkorbit.ClanRelationModuleType
import com.darkorbit.Faction
import com.darkorbit.LegacyModule
import com.darkorbit.ProtocolPacket
import com.darkorbit.ShipSelectionCommand
import com.darkorbit.VisualModifierCommand
import com.github.m9w.metaplugins.EntitiesModule
import com.github.m9w.game.HealthHolder
import com.github.m9w.game.PositionImpl

sealed class EntityImpl(protected val root: EntitiesModule, val id: Long, val name: String, x: Int, y: Int, var isVisible: Boolean = true): PositionImpl(x,y) {
    val health: HealthHolder = HealthHolder()
    open val designId: Int = -1
    open val faction: Faction = Faction.NONE
    open val diplomacy = ClanRelationModuleType.NONE
    open val clanTag: String = ""
    open val clanId: Int = -1
    open val modifiers: MutableList<VisualModifierCommand> = ArrayList()
    open val isSafe get() = faction == root.hero.faction || diplomacy == ClanRelationModuleType.ALLIED || diplomacy == ClanRelationModuleType.NON_AGGRESSION_PACT
    var lockOwnerId: Long = 0; private set
    val isOwned: Boolean get() = lockOwnerId == root.hero.id || lockOwnerId == 0L
    val lockOwner: ShipImpl? get() = root[lockOwnerId] as? ShipImpl

    open fun canInvoke(): Boolean = false
    open fun invoke(attack: Boolean = false): Boolean = false

    override fun update(packet: ProtocolPacket) {
        super.update(packet)
        health.update(packet)
        if (packet is ShipSelectionCommand) root.hero.target = this
        if (packet is LegacyModule) {
            packet.check("0|n|USH|$id") { lockOwnerId = root.hero.id }
            packet.check("0|n|LSH|$id|") { lockOwnerId = it[0].toLong() }
        }
    }

    protected fun <T> LegacyModule.check(prefix: String, block: (List<String>) -> T): T? = if (message.startsWith(prefix)) block.invoke(message.removePrefix(prefix).split('|')) else null

    override fun toString() = (if (faction != Faction.NONE) "<${faction.name}> " else "" ) + (if(clanTag.isEmpty()) "" else "[$clanTag] ") + name + "\n" +
            "ID: $id\n" +
            position.run { "Position ${"%.2f".format(x/100.0)} x ${"%.2f".format(y/100.0)}\n" } +
            health +
            (if(!isVisible) "INVISIBLE\n" else "") +
            (if (this !is HeroShip && this !is HeroPet) (if(isOwned) "OWNED\n" else "NOT OWNED\n") else "") +
            (if(modifiers.isNotEmpty()) modifiers.joinToString(", ") { it.modifier.name + if(it.count > 1) "${it.count}" else "" } + "\n" else "") +
            (if(designId != -1) "Design $designId\n" else "")

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        return id == (other as? EntityImpl)?.id
    }

    override fun hashCode(): Int {
        return id.hashCode()
    }
}
