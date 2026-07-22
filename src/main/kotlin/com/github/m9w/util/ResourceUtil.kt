package com.github.m9w.util

import io.netty.buffer.ByteBuf
import kotlin.script.experimental.host.StringScriptSource

object ResourceUtil {
    operator fun get(path: String) = String(ResourceUtil::class.java.classLoader.resources(path).findFirst().get().openStream().readAllBytes())

    fun getBytes(path: String): ByteArray = ResourceUtil::class.java.classLoader.resources(path).findFirst().get().openStream().readAllBytes()

    fun getScript(path: String) = StringScriptSource(ResourceUtil[path], path)

    fun <T>ByteBuf.use (block: ByteBuf.() -> T): T {
        try {
            return block()
        } finally {
            this.release()
        }
    }
}