package com.github.m9w.metaplugins

import com.darkorbit.LootModule
import com.darkorbit.POIType
import com.darkorbit.ShapeType
import com.darkorbit.ShipInitializationCommand
import com.github.m9w.feature.Scheduler
import com.github.m9w.client.GameEngine
import com.github.m9w.client.auth.ClientType
import com.github.m9w.client.auth.ExternalAPI
import com.github.m9w.client.auth.ExternalAuthenticationProvider
import com.github.m9w.client.auth.LoginPasswordAuthenticationProvider
import com.github.m9w.client.auth.ServerSidAuthenticationProvider
import com.github.m9w.client.auth.StaticAuthenticationProvider
import com.github.m9w.client.network.NetworkLayer
import com.github.m9w.context.context
import com.github.m9w.feature.annotations.OnEvent
import com.github.m9w.feature.annotations.OnPackage
import com.github.m9w.feature.annotations.Repeat
import com.github.m9w.feature.annotations.SystemEvents
import com.github.m9w.feature.waitMs
import com.github.m9w.game.PositionImpl
import com.github.m9w.game.PositionImpl.Companion.x
import com.github.m9w.game.PositionImpl.Companion.y
import com.github.m9w.game.entities.AssetImpl
import com.github.m9w.game.entities.BoxImpl
import com.github.m9w.game.entities.EntityImpl
import com.github.m9w.game.entities.HeroPet
import com.github.m9w.game.entities.HeroShip
import com.github.m9w.game.entities.JumpgateImpl
import com.github.m9w.game.entities.PetImpl
import com.github.m9w.game.entities.PoiImpl
import com.github.m9w.game.entities.ShipImpl
import com.github.m9w.plugins.Loader
import com.github.m9w.plugins.dao.DynamicModule
import com.github.m9w.util.isTimeout
import java.awt.*
import java.awt.event.KeyEvent
import java.awt.event.MouseAdapter
import java.awt.event.MouseEvent
import java.util.Collections
import java.util.WeakHashMap
import java.util.concurrent.Executors
import javax.swing.*
import kotlin.collections.HashSet

class EntitiesDebugUiModule(private val block: (AuthenticationProvider, DynamicModule) -> Unit) : JPanel(), Runnable {
    private val instances: MutableSet<InnerModule> = Collections.synchronizedSet(Collections.newSetFromMap(WeakHashMap()))
    private val instance: InnerModule? get() = instances.run { find { it.selected } ?: firstOrNull() }
    private val instanceSelector = JComboBox<InnerModule>()
    private var pointerEntity: EntityImpl? = null
    private var copy = HashSet<EntityImpl>()
    private var path = listOf<Pair<Int, Int>>()
    private val entityCanvas = JFrame("Entities canvas")
    private val exec = Executors.newFixedThreadPool(1) { Thread(it, "UI async").apply { isDaemon = true } }
    private var lastCopy = 0L

    override fun paintComponent(g: Graphics) {
        super.paintComponent(g)
        background = Color.black
        instance?.use { draw(g) }
    }

    private fun InnerModule.draw(g: Graphics) {
        g.color = Color.gray
        g.drawString("Map ${map.map.name}", 5, 15)

        entities.hero.windowPosition.let { (x, y) ->
            g.drawLine(x, 0, x, height)
            g.drawLine(0, y, width, y)
        }
        val viewMarkerSize = 6
        g.color(Color.lightGray) {
            map.frameRect.let { it.first.windowPosition to it.second.windowPosition }.let {
                g.drawLine(it.first.x, it.first.y, it.first.x + viewMarkerSize, it.first.y)
                g.drawLine(it.first.x, it.first.y, it.first.x, it.first.y + viewMarkerSize)
                g.drawLine(it.second.x, it.first.y, it.second.x - viewMarkerSize, it.first.y)
                g.drawLine(it.second.x, it.first.y, it.second.x, it.first.y + viewMarkerSize)
                g.drawLine(it.second.x, it.second.y, it.second.x - viewMarkerSize, it.second.y)
                g.drawLine(it.second.x, it.second.y, it.second.x, it.second.y - viewMarkerSize)
                g.drawLine(it.first.x, it.second.y, it.first.x, it.second.y - viewMarkerSize)
                g.drawLine(it.first.x, it.second.y, it.first.x + viewMarkerSize, it.second.y)
            }
        }

        if (isTimeout(lastCopy, ms = 100)) {
            lastCopy = System.currentTimeMillis()
            copy.clear()
            instances.filter { it.key == key }.mapNotNull { it.use { entities.heroOrNull } }.let { copy.addAll(it) }
            copy.addAll(dump)
            instances.filter { it != this && it.key != key }.flatMap { it.use { dump } }.let { copy.addAll(it) }
        }

        copy.filterIsInstance<PoiImpl>().forEach { g.drawPoi(it) }
        copy.filterIsInstance<JumpgateImpl>().forEach { g.drawGate(it) }
        copy.filterIsInstance<AssetImpl>().forEach { g.drawAsset(it) }
        copy.filterIsInstance<ShipImpl>().forEach { g.drawShip(it) }
        copy.filterIsInstance<BoxImpl>().forEach { g.drawBox(it) }
        if (entities.hero.isMoving && moveModule.nextPoints.size > 1) g.color(Color.cyan) { g.drawLine(moveModule.nextPoints) }
        if (path.size > 1) g.color(Color.yellow) { g.drawLine(listOf(entities.hero.position) + path) }
        pointerEntity?.let { g.drawText(it.toString(), 5, 30) }
        entities.hero.target?.let { g.drawText(it.toString(), width - 5, 15, true) }
    }

    private fun Graphics.drawLine(line: List<Pair<Int,Int>>) = line.zipWithNext { a, b -> a.windowPosition to b.windowPosition }.forEach { (a, b) -> drawLine(a.x, a.y, b.x, b.y) }

    private fun Graphics.drawText(text: String, x: Int, y: Int, alignRight: Boolean = false) = text.split('\n').filter { it.isNotEmpty() }.forEachIndexed { i, s -> drawString(s, if (alignRight) x-fontMetrics.stringWidth(s) else x, y + i * 15) }

    private fun Graphics.rect(pos: Pair<Int, Int>, size: Int, fill: Boolean = false) = if(fill) fillRect(pos.x-size/2, pos.y-size/2, size, size) else drawRect(pos.x-size/2, pos.y-size/2, size, size)

    private fun Graphics.oval(pos: Pair<Int, Int>, size: Int, fill: Boolean = false) = if(fill) fillOval(pos.x-size/2, pos.y-size/2, size, size) else drawOval(pos.x-size/2, pos.y-size/2, size, size)

    private fun Graphics.line(pos: Pair<Int, Int>, pos1: Pair<Int, Int>) = drawLine(pos.x, pos.y, pos1.x, pos1.y)

    private fun <T> Graphics.color(newColor: Color, block: ()->T): T = color.let { current -> color = newColor; block.invoke().also {color = current } }

    private fun Graphics.drawShip(ship: ShipImpl) = ship.windowPosition.let { pos ->
        if (ship.isMoving) color(Color.cyan) { line(pos, ship.destination.windowPosition) }
        if (ship.id == instance!!.use { entities.hero.id }) return
        color(if (ship is HeroPet || ship is HeroShip) if (ship.isValid) Color.white else Color.gray else if (ship.isSafe) Color.blue else Color.red) {
            rect(pos, when(ship) { is HeroShip -> 5; is PetImpl -> 2; else -> 4 }, ship is HeroShip)
        }
    }

    private fun Graphics.drawGate(gate: JumpgateImpl) = color(Color.gray) { gate.windowPosition.also { oval(it, 11) } }.let { pos -> color(if(gate.initiated) Color.cyan else Color.yellow) { if (gate.canInvoke()) oval(pos, 9, gate.initiated) } }

    private fun Graphics.drawAsset(asset: AssetImpl) = color(if (asset.isSafe) Color.green else Color.red) {
        val pos = asset.windowPosition.also { oval(it, 7, true) }
        if (asset.isMoving) color(Color.cyan) { line(pos, asset.destination.windowPosition) }
        if (asset.canInvoke()) color(Color.yellow) { oval(pos, 9) }
    }

    private fun Graphics.drawBox(asset: BoxImpl) = when (asset.type) {
        BoxImpl.Type.MINE -> drawMine(asset)
        BoxImpl.Type.BOX, BoxImpl.Type.ORE -> { color(Color.yellow) { rect(asset.windowPosition, 4, asset.canInvoke()) } }
        else -> Unit
    }

    private fun Graphics.drawMine(asset: BoxImpl) = color(Color.pink) { rect(asset.windowPosition, 4, true) }

    private fun Graphics.drawPoi(poi: PoiImpl) = color(if (poi.type == POIType.NO_ACCESS) Color.gray else Color.magenta) {
        when (poi.shapeType) {
            ShapeType.CIRCLE -> poi.windowPosition.let { (x, y) -> (poi.radius.xWindow to poi.radius.yWindow).let { (xr, yr) -> drawOval(x - xr, y - yr, 2 * xr, 2 * yr) } }
            ShapeType.RECTANGLE, ShapeType.POLYGON -> poi.cords.map { it.windowPosition }.let { cords ->
                drawPolygon(cords.map { it.first }.toIntArray(), cords.map { it.second }.toIntArray(), cords.size)
            }
        }
    }

    private val Int.xWindow get() = instance!!.use { (toDouble() / map.map.width * width).toInt() }
    private val Int.yWindow get() = instance!!.use { (toDouble() / map.map.height * height).toInt() }
    private val Pair<Int, Int>.windowPosition: Pair<Int, Int> get() = first.xWindow to second.yWindow
    private val PositionImpl.windowPosition: Pair<Int, Int> get() = position.windowPosition

    init {
        val scale = 4
        preferredSize = Dimension(210*scale, 131*scale)
        SwingUtilities.invokeLater { entityCanvas.apply {
            defaultCloseOperation = JFrame.EXIT_ON_CLOSE
            contentPane.add(this@EntitiesDebugUiModule)
            pack()
            setLocationRelativeTo(null)
            isVisible = true
        } }

        addMouseMotionListener(object : MouseAdapter() {
            override fun mouseMoved(e: MouseEvent) {
                instance?.use {
                    val pointer = e.point.mapPosition
                    pointerEntity = copy.filter { it !is PoiImpl && it != entities.hero }.minByOrNull { it.distanceTo(pointer) }
                        ?.takeIf { it.distanceTo(pointer) < 125 }
                        ?: copy.firstOrNull { it is PoiImpl && it.containsPoint(pointer.position)} ?: entities.hero
                    path = pathTracer.traceTo(pointer.position)
                }
            }
        })

        addMouseListener(object : MouseAdapter() {
            override fun mouseClicked(e: MouseEvent) {
                instance?.use {
                    if (e.button == 1) entities.hero.moveTo(e.point.mapPosition.position)
                    if (e.button == 3) pointerEntity?.let {
                        if (it is HeroShip && it != entities.hero) instances.find { instance -> instance.use { entities.hero == it } }?.selectContainer()
                        else entities[it.id]?.invoke()
                    }
                }
            }
        })
        Thread(this, "UI").apply { isDaemon = true }.start()
        showControls()
    }

    private fun showControls() {
        instanceSelector.removeAllItems()
        instanceSelector.addActionListener { (instanceSelector.selectedItem as? InnerModule)?.selectContainer() }
        SwingUtilities.invokeLater {
            val frame = JFrame("Controls")
            frame.pack()
            frame.setLocationRelativeTo(null)
            frame.setSize(300, 445)

            fun JPanel.line(vertical: Boolean = false, block: JPanel.() -> Unit) = add(JPanel().apply {
                setLayout(BoxLayout(this, if(vertical) BoxLayout.Y_AXIS else BoxLayout.X_AXIS))
                block()
                setBorder(BorderFactory.createEmptyBorder(3, 10, 2, 5))
            }).let { this@line }

            fun JPanel.button(name: String, block: InnerModule?.() -> Unit) = add(JButton(name).apply { addActionListener {
                if (instance != null) instance?.use(block) else null.block()
            }
            })
            fun JPanel.buttonWithAll(name: String, block: InnerModule.() -> Unit) {
                button(name) { instance?.block() }
                button("for All") { instances.forEach { it.use { block() } } }
            }
            val clientTypes = ClientType.entries.joinToString()

            frame.contentPane = JPanel().line(true) {
                line {
                    button("LoginPass") { InputDialog(frame, "Client type($clientTypes)", "Login", "Password") {
                        block(AuthenticationProvider.byLoginPassword(this["Login"]!!, this["Password"]!!, ClientType.valueOf(this["Client type"]!!)).duplicateCheck, innerModule)
                    } }
                    button("ServerSID") { InputDialog(frame, "Client type($clientTypes)", "Server", "SID") {
                        block(AuthenticationProvider.byServerSid(this["Server"]!!, this["SID"]!!, ClientType.valueOf(this["Client type"]!!)).duplicateCheck, innerModule)
                    } }
                    button("External") { InputDialog(frame, "Login") {
                        block(AuthenticationProvider.byLoginExternal(this["Login"]!!).duplicateCheck, innerModule)
                    } }
                }
                add(instanceSelector)

                line {
                    button("Toggle PET") { this?.entities?.hero?.pet?.deactivate() ?: this?.entities?.hero?.enablePet() }
                    add(JButton("Disconnect selected").apply { addActionListener { (instanceSelector.selectedItem as? InnerModule)?.apply {
                        scheduler.close()
                        instances.remove(this)
                        instanceSelector.removeItem(this)
                    } } })
                }
                line { buttonWithAll("Set config 1") { entities.hero.shipConfig = 1 } }
                line { buttonWithAll("Set config 2") { entities.hero.shipConfig = 2 } }
                line { buttonWithAll("Init IDLE Mode") { engine.initState = GameEngine.State.IDLE } }
                line { buttonWithAll("Init Normal Mode") { engine.initState = GameEngine.State.NORMAL } }
                line { buttonWithAll("IDLE Mode") { engine.state = GameEngine.State.IDLE } }
                line { buttonWithAll("Normal Mode") { engine.state = GameEngine.State.NORMAL } }
                line { buttonWithAll("Traveling Mode") { engine.state = GameEngine.State.TRAVELING } }
                line { buttonWithAll("Escaping Mode") { engine.state = GameEngine.State.ESCAPING } }
                line { buttonWithAll("Logout") { engine.logout() } }
                line {
                    button("Show/Hide canvas") { entityCanvas.isVisible = !entityCanvas.isVisible }
                    button("All External") {
                        ExternalAPI.getAccounts().forEach { account -> exec.submit {
                            runCatching { block(AuthenticationProvider.byLoginExternal(account).duplicateCheck, innerModule) }
                                .onFailure { println("Authorization failure for $account because ${it.message}") ; it.printStackTrace() }
                        } }
                    }
                }
                line {
                    button("Debug send") { NetworkLayer.debugSend = !NetworkLayer.debugSend }
                    button("Debug receive") { NetworkLayer.debugReceive = !NetworkLayer.debugReceive }
                }
                add(Box.createRigidArea(Dimension(0, 12000)))
            }
            frame.isVisible = true
        }
    }

    @get:Synchronized
    private val AuthenticationProvider.duplicateCheck: AuthenticationProvider get() {
        if (instances.any { it.auth.userID == userID }) throw RuntimeException("Account $userID already exist")
        return this
    }

    private val Point.mapPosition: PositionImpl get() = instance!!.use { PositionImpl((x.toDouble() / width * map.map.width).toInt(), (y.toDouble() / height * map.map.height).toInt()) }

    override fun run() { while (true) {
        if (entityCanvas.isVisible) {
            repaint()
            Thread.sleep(1000/60)
        } else {
            Thread.sleep(1000)
        }
    } }

    val innerModule = Loader.dynamicModuleBuilder(InnerModule::class, mutableListOf()) { InnerModule() }!!

    private inner class InnerModule {
        val auth: AuthenticationProvider by context
        val pathTracer: PathTracer by context
        val moveModule: MoveModule by context
        val entities: EntitiesModule by context
        val engine: GameEngine by context
        val scheduler: Scheduler by context
        val map: MapModule by context
        val key: String get() = "${auth.address}|${map.map.id}"
        var selected: Boolean = false; private set
        private var name = "_-_ Login in progress..."
        var dump: Set<EntityImpl> = HashSet()
        var userName: String? = null
        init { instanceSelector.addItem(this) }

        @OnEvent(SystemEvents.ON_CONNECT)
        fun onConnect() {
            name = "_-_ - ${userName ?: auth} [N0_LOGIN]"
        }

        @OnEvent(SystemEvents.ON_DISCONNECT)
        fun onDisconnect() {
            name = "_-_ - ${userName ?: auth} [DISCONNECTED]"
        }

        @OnPackage
        private suspend fun init(init: ShipInitializationCommand) {
            waitMs(0)
            userName = init.userName
            name = "${map.map.name} - $userName"
            instanceSelector.repaint()
            scheduler
            instances.add(this)
        }

        @Repeat(100)
        private fun clone() {
            if (isVisible) dump = entities.values.filter { it !is HeroShip }.toSet()
        }

        fun selectContainer() = instances.forEach { it.selected = false }.also { selected = true }
        fun <T> use(block: InnerModule.() -> T): T = scheduler.runWithContext { block() }
        override fun toString() = name
    }

    private class InputDialog(owner: Frame?, vararg fields: String, private val block: Map<String, String>.() -> Unit) : JDialog(owner, "Input Dialog", true) {
        private var jFields: MutableMap<String, () -> String> = mutableMapOf()
        private var okButton: JButton = JButton("OK")
        private var cancelButton: JButton = JButton("Cancel")

        init {
            val inputPanel = JPanel(GridLayout(fields.size, 2, 5, 5)).apply {
                setBorder(BorderFactory.createEmptyBorder(10, 10, 10, 10))
                fields.forEach { label ->
                    if (label.contains("(")) {
                        val nameParts = label.split("(", limit = 2)
                        add(JLabel(nameParts[0]))
                        add(JComboBox<String>()
                            .apply { nameParts[1].removeSuffix(")").split(",").map(String::trim).forEach (this::addItem) }
                            .also { jFields[nameParts[0]] = { it.selectedItem?.toString() ?: "" } })
                    } else {
                        add(JLabel(label))
                        add(JTextField(20).also { jFields[label] = it::getText })
                    }
                }
            }
            val buttonPanel = JPanel(FlowLayout(FlowLayout.RIGHT)).apply { add(okButton); add(cancelButton) }
            okButton.addActionListener { isVisible = false; block.invoke(jFields.entries.associate { (k, v) -> k to v.invoke() }) }
            cancelButton.addActionListener { isVisible = false }
            getRootPane().registerKeyboardAction({ isVisible = false }, KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0), WHEN_IN_FOCUSED_WINDOW)
            getRootPane().setDefaultButton(okButton)
            layout = BorderLayout(10, 10)
            add(inputPanel, BorderLayout.CENTER)
            add(buttonPanel, BorderLayout.SOUTH)
            pack()
            setLocationRelativeTo(owner)
            isVisible = true
        }
    }
}
