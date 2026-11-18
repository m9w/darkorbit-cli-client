package com.github.m9w.metaplugins

import com.darkorbit.CooldownType
import com.darkorbit.MenuActionRequestActionType
import com.darkorbit.TimerState
import com.github.m9w.feature.Classifier

interface SlotBar : Classifier<SlotBar> {
    val standard: List<Slot?>
    val premium: List<Slot?>
    val proAction: List<Slot?>

    val allSlots: Map<String, Slot>

    fun get(menuItemId: String): Slot?

    fun get(timer: CooldownType): Timer

    suspend fun waitTimer(timer: CooldownType, interruptKey: String = "")

    interface Slot : Timer {
        val category: String

        val visible: Boolean
        val activatable: Boolean
        val available: Boolean
        val blocked: Boolean
        val buyable: Boolean
        val counterValue: Long
        val menuItemId: String
        val selected: Boolean

        fun activate(type: MenuActionRequestActionType = MenuActionRequestActionType.SELECT)

        fun move(slotBarIdFrom: String, slotBarIdTo: String, slotIdFrom: Int, slotIdTo: Int)
    }

    interface Timer {
        val timerGroup: CooldownType
        val time: Long
        val maxTime: Long
        val timerState: TimerState

        suspend fun waitTimer(interruptKey: String = "")
    }
}