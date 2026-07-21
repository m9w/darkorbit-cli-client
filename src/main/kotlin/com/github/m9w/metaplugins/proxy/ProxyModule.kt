package com.github.m9w.metaplugins.proxy

import com.github.m9w.config.accountConfig
import com.github.m9w.context.optionalContext
import com.github.m9w.feature.Classifier
import java.io.Closeable
import java.net.InetSocketAddress
import java.nio.channels.AsynchronousByteChannel


class ProxyModule(private var proxy: Proxy? = null) : Classifier<ProxyModule>, Closeable {
    val pool: ProxyPool? by optionalContext
    var prefer: String by accountConfig("")

    fun performConnect(dest: InetSocketAddress): AsynchronousByteChannel? {
        try {
            return (proxy ?: pool?.getProxy(prefer).also {
                proxy = it
                prefer = it?.publicIp ?: ""
            })?.openTunnel(dest)
        } catch (t: Throwable) {
            degradationReport()
            throw t
        }
    }

    fun degradationReport() {
        val proxy = this.proxy ?: return
        val pool = this.pool ?: return
        if (pool.degradationReport(proxy))
            releaseProxy()
    }

    fun ipRestricted() {
        val pool = this.pool ?: return
        pool.ipRestricted(this.proxy)
        releaseProxy()
    }

    fun releaseProxy() {
        val proxy = this.proxy ?: return
        val pool = this.pool ?: return
        pool.releaseProxy(proxy)
        this.proxy = null
    }

    override fun toString(): String = proxy?.run { "$type://$host:$port" } ?: "DIRECT:pr"

    override fun close() {
        releaseProxy()
    }
}