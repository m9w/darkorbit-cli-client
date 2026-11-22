import com.darkorbit.*
import com.github.m9w.client.GameEngine
import com.github.m9w.context.context
import com.github.m9w.feature.annotations.OnPackage
import com.github.m9w.feature.waitMs
import com.github.m9w.metaplugins.SlotBar

class SlotBarImpl : SlotBar {
    override val standard: ArrayList<SlotBar.Slot?> = ArrayList(10)
    override val premium: ArrayList<SlotBar.Slot?> = ArrayList(10)
    override val proAction: ArrayList<SlotBar.Slot?> = ArrayList(10)

    private val engine: GameEngine by context
    override val allSlots = HashMap<String, SlotImpl>()
    private val timers = HashMap<CooldownType, TimerImpl>()

    init {
        repeat(10) {
            standard.add(null)
            premium.add(null)
            proAction.add(null)
        }
        standard.trimToSize()
        premium.trimToSize()
        proAction.trimToSize()
    }

    override fun get(menuItemId: String): SlotBar.Slot? = allSlots[menuItemId]

    override fun get(timer: CooldownType): TimerImpl = timers.computeIfAbsent(timer, ::TimerImpl)

    override suspend fun waitTimer(timer: CooldownType, interruptKey: String) = get(timer).waitTimer(interruptKey)

    @OnPackage
    private fun event(menuInitCommand: MenuInitializationCommand) {
        menuInitCommand.categories.forEach(::event)
        menuInitCommand.slotBars.forEach(::event)
    }

    @OnPackage
    private fun event(categoryInitCommand: MenuCategoryInitializationCommand) {
        categoryInitCommand.menuItems.forEach { item ->
            val slot = allSlots[item.status.menuItemId]?.apply {
                update(item.status)
                update(item.timer)
            }
            if (slot == null) allSlots[item.status.menuItemId] = SlotImpl(category = categoryInitCommand.categoryId, item)
        }
    }

    @OnPackage
    private fun event(slotBarCommand: SlotBarInitializationCommand) {
        val slotBar = getSlotsBar(slotBarCommand.slotBarId)
        (0 until 10).forEach { slotBar[it] = null }
        if (slotBarCommand.visible) slotBarCommand.slots.forEach { slotBar[it.slotId-1] = get(it.menuItemId) }
    }

    @OnPackage
    private fun event(statusCommand: MenuItemStatusCommand) = allSlots[statusCommand.menuItemId]?.update(statusCommand)

    @OnPackage
    private fun event(timerCommand: MenuItemTimerCommand) = allSlots[timerCommand.menuItemId]?.update(timerCommand)

    @OnPackage
    private fun event(timerCommand: MenuItemCooldownGroupTimerCommand) = timers[timerCommand.cooldownType.typeValue]?.update(timerCommand)

    @OnPackage
    private fun event(cooldownCommand: CooldownStartedCommand) {
        val timer = get(cooldownCommand.type.typeValue)
        timer.time = cooldownCommand.seconds.toLong()
        timer.timerState = TimerState.COOLING_DOWN
    }

    @OnPackage
    private fun event(cooldownCommand: CooldownReachedCommand) {
        val timer = get(cooldownCommand.type.typeValue)
        timer.time = 0L
        timer.timerState = TimerState.READY
    }

    private fun getSlotsBar(slotBar: String) = when(slotBar) {
        "standardSlotBar" -> standard
        "premiumSlotBar" -> premium
        "proActionBar" -> proAction
        else -> throw IllegalStateException("Unexpected slot bar id: $slotBar")
    }

    inner class SlotImpl(override val category: String, init: MenuItemInitializationCommand, val timer: TimerImpl = get(init.cooldownGroup.typeValue)) : SlotBar.Slot, SlotBar.Timer by timer {
        override var menuItemId = init.status.menuItemId
        override var visible = init.status.visible
        override var activatable = init.status.activatable
        override var available = init.status.available
        override var blocked = init.status.blocked
        override var buyable = init.status.buyable
        override var counterValue = init.status.counterValue
        override var selected = init.status.selected

        override fun activate(type: MenuActionRequestActionType) {
            engine.send<MenuActionRequest> {
                actionType = type
                menuItemId = this@SlotImpl.menuItemId
                sourceType = if (standard.contains(this@SlotImpl) || premium.contains(this@SlotImpl) || proAction.contains(this@SlotImpl)) SourceType.SLOT_BAR else SourceType.ITEM_BAR
            }
        }

        override fun move(slotBarIdFrom: String, slotBarIdTo: String, slotIdFrom: Int, slotIdTo: Int) {
            engine.send<SlotBarConfigSetRequest> {
                menuItemId = this@SlotImpl.menuItemId
                this.slotBarIdFrom = slotBarIdFrom
                this.slotBarIdTo = slotBarIdTo
                this.slotIdFrom = slotIdFrom
                this.slotIdTo = slotIdTo
            }
        }

        fun update(statusCommand: MenuItemStatusCommand) {
            visible = statusCommand.visible
            activatable = statusCommand.activatable
            available = statusCommand.available
            blocked = statusCommand.blocked
            buyable = statusCommand.buyable
            counterValue = statusCommand.counterValue
            menuItemId = statusCommand.menuItemId
            selected = statusCommand.selected
        }

        fun update(timerCommand: MenuItemTimerCommand) {
            timer.update(timerCommand)
        }

        override fun toString(): String {
            return ("[".takeIf { selected } ?: "") + ("#".takeIf { blocked } ?: "") + menuItemId + ("]".takeIf { selected } ?: "") +
                    (if (counterValue > 1) " ($counterValue)" else "") +
                    (if (timer.timerState != TimerState.READY) " { $timer }" else "")
        }
    }

    class TimerImpl(override val timerGroup: CooldownType) : SlotBar.Timer {
        private var timerStarted: Long = 0
        override var time = 0L
            get() = (field + timerStarted - System.currentTimeMillis()).coerceIn(0, maxTime)
        override var maxTime = 0L
        override var timerState = TimerState.READY

        override suspend fun waitTimer(interruptKey: String) {
            if (timerState == TimerState.READY) return
            waitMs((maxTime - time)*1000, interruptKey)
        }

        fun update(timerCommand: MenuItemTimerCommand) {
            timerStarted = System.currentTimeMillis()
            time = timerCommand.time
            maxTime = timerCommand.maxTime
            timerState = timerCommand.timerState.timerStateValue
        }

        fun update(timerCommand: MenuItemCooldownGroupTimerCommand) {
            timerStarted = System.currentTimeMillis()
            time = timerCommand.time
            maxTime = timerCommand.maxTime
            timerState = timerCommand.timerState.timerStateValue
        }

        override fun toString(): String {
            return when(timerState) {
                TimerState.READY -> "R"
                TimerState.COOLING_DOWN -> "W"
                TimerState.ACTIVE -> "A"
            } + " $time / $maxTime"
        }
    }
}
/** @m9w/darkorbit-cli-client
 * pfDpxWSqHHi81UBpFWvey7zNn+WmLisTPCvNSMTRqr5GpwypbV8BESpkXHKP8dc0nhJQqqjIFJStNUZt9l5VP/0xBw10uinolDpf
 * mZiwAR7VGsTnZf8DftBJHepuDprL0vr/fakpXC5snEWVvADdvQx6yuk6UWkQKRZVsO7wVnbGc4a+cjuz0SMaD5JMscYZf0lZdKFw
 * r0NcgPmLf8F3UZVBOK8za8Y4WEOrbnE5m1NzxOCF/j3n53gtVmv4uOhJXu1ukcsLpb+OeCA7PgvRGbWSz2zIDgWDbbMRPEK0XiVQ
 * y0FG/jaGm04XItThd5waScp/nRt1whpZKYOQE9regjxkS0ay1ZnTr108PGJg4nVE1L4XsJfifLb2Hl7vHvo6omDC7/0iBOzv8Cc0
 * I9b8g1xDbge7EEUdb9NIpBk1Nst4+63cBTjVwfVSi6ZxHc7f7tf0RF+xtwM9CDDHs7VAz18V68cFdY9AhJdtqf9Fvtw2fLKk3Dr8
 * fTDYwtazijABcgptTkBnCZuDvyLNxD9Rd+Cs/M9hXivDOlKWEfhaM823PszuJ6pSGztJB10GlhwwC/XA/BTlukzhlFGe+6bhs30N
 * I/ANG03ssAbsrMRIx3ugBZX1nLSLpdrwd4/JjnBaQxyzlLit3O6g05wkK6BbMSfYpAJPulixWmgp6evgKt4=
 * */