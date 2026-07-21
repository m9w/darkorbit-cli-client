package com.github.m9w.metaplugins.proxy

object EnvProxyPool : ProxyPool() {
    private var isInit = false

    @Synchronized
    override fun getProxy(prefer: String): Proxy {
        if (!isInit) {
            (System.getenv("proxy_list") ?: "")
                .split("[,;\\n\\t]".toRegex())
                .filter { it.isNotEmpty() }
                .map { Proxy(it) }
                .resolvePublicIps
                .distinctBy { it.first }
                .forEach { (_, proxy) -> addProxy(proxy) }
            isInit = true
        }
        return super.getProxy(prefer)
    }

    override fun toString(): String = proxies.toString()
}