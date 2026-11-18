package com.github.m9w.util

import com.google.gson.Gson
import kotlin.reflect.jvm.javaType
import kotlin.reflect.typeOf

data class NpcDefinition (
    val AssetId: String,
    val ClassId: String,
    val Name: String,
    val Comment: String,
    val Icon: String,
    val TypeId: String,
    val MinimapIcon: String,
    val DefaultCharacter: String,
    val ExpansionClassID: String,
    val ClickPriority: Int,
    val ClickRadius: Int,
    val ExplodeTypeID: Int,
    val IsLegendaryEventNpc: Boolean,
    val LaserClassId: Int,
    val NpcId: Int,
    val PlayLoop: Boolean,
    val ShipId: Int
){
    companion object {
        val mapping: Map<String, NpcDefinition> by lazy { load() }
        private fun load(): Map<String, NpcDefinition> {
            val scope: List<NpcDefinition> = Gson().fromJson(ResourceUtil["NPC.json"], typeOf<List<NpcDefinition>>().javaType)
            return scope.associateBy { it.TypeId }
        }
        operator fun get(typeId: String): NpcDefinition? = mapping[typeId]
    }
}