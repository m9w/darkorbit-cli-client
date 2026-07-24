package com.github.m9w.feature

import com.darkorbit.ProtocolPacket
import com.github.m9w.client.GameEngine
import com.github.m9w.context.Context
import com.github.m9w.context.Context.Companion.enterToContext
import com.github.m9w.context.context
import com.github.m9w.feature.suspend.ExceptPacketException
import com.github.m9w.plugins.dao.DynamicModuleInstance
import com.github.m9w.protocol.Factory.className
import java.io.Closeable
import java.lang.RuntimeException
import java.util.HashMap
import java.util.TreeMap
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.atomic.AtomicReference
import kotlin.reflect.KFunction
import kotlin.reflect.full.callSuspend
import kotlin.reflect.jvm.isAccessible

class Scheduler : Runnable, Closeable, Classifier<Scheduler> {
    private val eventPacketQueue = ConcurrentLinkedQueue<ProtocolPacket>()
    private val eventQueue = ConcurrentLinkedQueue<Pair<String, String>>()
    private val eventHandlers: MutableMap<String, MutableSet<PendingFuture<*>>> = HashMap()
    private val timerQueue = TreeMap<Long, MutableList<() -> Unit>>()
    private val timerCancellationKeys = HashMap<String, MutableList<(Throwable?) -> Unit>>()
    @Suppress("PLATFORM_CLASS_MAPPED_TO_KOTLIN")
    private val lock = Object()
    private val hasEvents get() = !eventPacketQueue.isEmpty() || !eventQueue.isEmpty()
    private val engine: GameEngine by context
    private val modules = mutableSetOf<DynamicModuleInstance>()
    private val thread: Thread = Thread(this, "Scheduler")
    private var isClosed = false

    fun init(context: Set<DynamicModuleInstance>) {
        modules.addAll(context)
        thread.start()
    }

    private fun performTimer(): Long {
        if (timerQueue.isEmpty()) return Long.MAX_VALUE
        val key = timerQueue.firstKey() - System.currentTimeMillis()
        if (key <= 0) timerQueue.pollFirstEntry().value.forEach { it() }
        return key
    }

    private fun performHandler() {
        while (true) {
            val packet = eventPacketQueue.poll() ?: break
            eventHandlers[packet.className]?.let { handlerSet ->
                handlerSet.removeIf { handler ->
                    handler.perform(packet)
                    !handler.persist
                }
            }
        }

        while (true) {
            val (event, body) = eventQueue.poll() ?: break
            eventHandlers["@$event"]?.forEach { it.perform(body) }
        }
    }

    fun resumeIn(future: Future<Unit>, ms: Long, interruptKey: String) {
        val resume: AtomicReference<() -> Unit> = AtomicReference()
        val interrupt: (t: Throwable?)->Unit = {
            timerQueue[ms]?.remove (resume.get())
            future.interrupt(it ?: RuntimeException("External interrupt"))
        }
        resume.set {
            if (interruptKey.isNotEmpty()) timerCancellationKeys[interruptKey]?.remove(interrupt)
            future.resume(Unit)
        }
        if (interruptKey.isNotEmpty()) timerCancellationKeys.getOrPut(interruptKey) { mutableListOf() } += interrupt
        schedule(ms, resume.get())
    }

    fun cancelWaitMs(key: String, t: Throwable? = null) = timerCancellationKeys.remove(key)?.forEach { it.invoke(t) }

    fun interruptIn(future: Future<*>, ms: Long, t: Throwable, block: ()->Unit = {}) = schedule(ms) { block(); future.interrupt(t) }

    fun sendEvent(packet: ProtocolPacket) {
        if (isClosed) return
        eventPacketQueue.offer(packet)
        synchronized(lock) { lock.notifyAll() }
    }

    fun sendEvent(event: String, body: String = "", async: Boolean = false) {
        if (isClosed) return
        val sameThread = thread == Thread.currentThread()
        if (!async && sameThread) {
            eventHandlers["@$event"]?.forEach { it.perform(body) }
        } else {
            eventQueue.offer(event to body)
            if (!sameThread) synchronized(lock) { lock.notifyAll() }
        }
    }

    fun <T> addPendingFuture(
        future: Future<T>,
        waitFor: Set<String>,
        exceptOn: Set<String> = emptySet(),
        cancelTimeout: AtomicReference<(() -> Unit)?>) : PendingFuture<T> {
        val pendingFuture = PendingFuture(waitFor::contains,
            { result: T -> cancelTimeout.get()?.invoke(); future.resume(result) },
            { cancelTimeout.get()?.invoke(); future.interrupt(ExceptPacketException(it)) }
        )
        (waitFor + exceptOn).forEach { addHandler(it, pendingFuture) }
        return pendingFuture
    }

    private fun <T> addHandler(key: String, handler: PendingFuture<T>) {
        eventHandlers.computeIfAbsent(key) { ConcurrentHashMap.newKeySet() }.add(handler)
    }

    fun remove(pendingFuture: PendingFuture<*>) {
        eventHandlers.values.forEach { it.remove(pendingFuture) }
    }

    private fun DynamicModuleInstance.scheduleHandlers() {
        module.onPackageHandlers.forEach { Handler<ProtocolPacket>(it.packet.simpleName!!, it.method, instance).schedule() }
        module.repeatableHandlers.forEach { Repeatable(it.interval, it.method, instance, it.noDelay).schedule() }
        module.onEventHandlers.forEach { Handler<String>("@"+it.event, it.method, instance).schedule() }
    }

    override fun run() {
        Context.use { ctx ->
            ctx.add(modules)
            modules.forEach { module -> module.scheduleHandlers() }
            while (!isClosed) {
                try {
                    while (hasEvents) performHandler()
                    val nextIteration = performTimer()
                    if (nextIteration > 0) {
                        val delta = if (nextIteration > 10000) 5000
                        else if (nextIteration > 100) nextIteration
                        else nextIteration/2 + 5
                        synchronized(lock) { lock.wait(delta) }
                    }
                } catch (_: InterruptedException) {
                } catch (e: Exception) {
                    e.printStackTrace()
                }
            }
            runCatching { engine.stop("Scheduler interrupted") }
        }
    }

    fun schedule(delay: Long = 0, callback: () -> Unit): () -> Unit {
        val key = System.currentTimeMillis() + delay
        timerQueue.getOrPut(key) { mutableListOf() }.add(callback)
        if (delay == 0L) synchronized(lock) { lock.notifyAll() }
        return { timerQueue[key]?.remove(callback) }
    }

    fun <T> runWithContext(block: () -> T): T = thread.enterToContext(block)

    fun join() = thread.join()

    override fun close() {
        isClosed = true
        thread.interrupt()
    }

    @Suppress("UNCHECKED_CAST")
    class PendingFuture<T>(private val isSuccess: ((String) -> Boolean)? = null,
                           private val onSuccess: (T) -> Unit,
                           private val onException: ((ProtocolPacket) -> Unit)? = null,
                           val persist: Boolean = false) {
        fun perform(packet: ProtocolPacket) {
            if (isSuccess?.invoke(packet.className) ?: true) onSuccess(packet as T)
            else onException?.invoke(packet)
        }
        fun perform(body: String) = onSuccess(body as T)
    }

    private inner class Repeatable(private val interval: Long, private val method: KFunction<*>, private val instance: Any, private var noDelay: Boolean = false) : SchedulerEntity(this, method.isSuspend) {
        init { method.isAccessible = true }
        override fun postAction() = schedule()
        override fun schedule() {
            schedule(if (noDelay) 0 else interval) {
                val suspendAction = if (method.isSuspend) suspend { method.callSuspend(instance) } else null
                val plainAction = if (!method.isSuspend) { -> method.call(instance) } else null
                run(suspendAction, plainAction)
            }
            noDelay = false
        }
    }

    private inner class Handler<T>(private val packetType: String, private val method: KFunction<*>, private val instance: Any) : SchedulerEntity(this, method.isSuspend) {
        init { method.isAccessible = true }
        override fun schedule() {
            val pf = PendingFuture<T>(onSuccess = {
                val suspendAction = if (method.isSuspend) {
                    if (method.parameters.size == 1) suspend { method.callSuspend(instance) }
                    else suspend { method.callSuspend(instance, it) }
                } else null
                val plainAction = if (!method.isSuspend) {
                    if (method.parameters.size == 1) { -> method.call(instance) }
                    else { -> method.call(instance, it) }
                } else null
                run(suspendAction, plainAction)
            }, persist = true)
            addHandler(packetType, pf)
        }
    }
}