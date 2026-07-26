package com.github.m9w.metaplugins.proxy

import com.github.m9w.feature.Classifier
import com.github.m9w.feature.timePrefix
import com.github.m9w.feature.waitOnEvent
import com.github.m9w.util.isTimeout
import com.github.m9w.util.ms
import com.github.m9w.util.printlnErr
import java.lang.System.currentTimeMillis
import java.util.concurrent.Callable
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger

abstract class ProxyPool : Classifier<ProxyPool>  {
    protected open val DEGRADATION_THRESHOLD: Int = 10
    protected val proxies: MutableMap<Proxy, Metadata> = ConcurrentHashMap()
    private val connections: MutableMap<String, AtomicInteger> = ConcurrentHashMap()
    private val executor = Executors.newFixedThreadPool(32) { Thread(it).apply { isDaemon = true; name = "ProxyPool#$id" } }

    open fun getProxy(prefer: String): Proxy {
        proxies.values.forEach {
            while (it.degradationLevel > 0 && isTimeout(it.reportedWhen, min=1)) {
                it.reportedWhen += 60_000
                it.degradationLevel--
            }
        }
        val entry = proxies.entries
            .find { it.value.ip == prefer && it.value.connections.get() < 5 && it.value.degradationLevel < DEGRADATION_THRESHOLD}
            ?: proxies.filter { it.value.connections.get() < 5 && it.value.degradationLevel < DEGRADATION_THRESHOLD }
            .minByOrNull { it.value.connections.get() * 100 + it.value.degradationLevel }
        return entry?.also { it.value.connections.incrementAndGet() }?.key ?: throw NoAvailableProxyException()
    }

    open fun addProxy(proxy: Proxy) {
        proxies[proxy] = Metadata(this, proxy.publicIp)
    }

    open fun removeProxy(proxy: Proxy) {
        proxies.remove(proxy)
    }

    suspend fun getRealIp(proxy: Proxy): String = waitOnEvent(ms(sec = 30)) { callback -> executor.submit { callback(proxy.requestPublicIp()) } }

    fun releaseProxy(proxy: Proxy) {
        proxies[proxy]?.run {
            connections.decrementAndGet()
            println("[$timePrefix] [ProxyPool] ${proxy.publicIp} released. Connections: $connections, degradation: $degradationLevel")
        }
    }

    fun degradationReport(proxy: Proxy?): Boolean = proxies[proxy]?.run {
        degradationLevel++
        printlnErr("[$timePrefix] [ProxyPool] ${proxy?.publicIp} reported. Connections: $connections, degradation: $degradationLevel")
        reportedWhen = currentTimeMillis()
        degradationLevel >= DEGRADATION_THRESHOLD
    } ?: false

    fun ipRestricted(proxy: Proxy?): Unit = proxies[proxy]?.run {
        degradationLevel = 10
        reportedWhen = currentTimeMillis() + 600_000
    } ?: Unit

    data class Metadata(val pool: ProxyPool, val ip: String, var degradationLevel: Int = 0, var reportedWhen: Long = 0) {
        val connections: AtomicInteger = pool.connections.computeIfAbsent(ip) { AtomicInteger() }
    }

    protected val List<Proxy>.resolvePublicIps: List<Pair<String, Proxy>>
        get() = map { Callable { it.publicIp to it } }
            .let { executor.invokeAll(it) }
            .map { it.get() }
            .filter { it.second.publicIp != "-" }

    protected class NoAvailableProxyException : RuntimeException()
}