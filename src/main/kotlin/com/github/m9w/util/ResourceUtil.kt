package com.github.m9w.util

import io.netty.buffer.ByteBuf
import java.util.concurrent.TimeUnit
import java.util.concurrent.locks.ReentrantLock
import kotlin.script.experimental.host.StringScriptSource

object ResourceUtil {
    operator fun get(path: String) = String(ResourceUtil::class.java.classLoader.resources(path).findFirst().get().openStream().readAllBytes())

    fun getBytes(path: String): ByteArray = ResourceUtil::class.java.classLoader.resources(path).findFirst().get().openStream().readAllBytes()

    fun getScript(path: String) = StringScriptSource(ResourceUtil[path], path)

    fun <T>ByteBuf.use(block: ByteBuf.() -> T): T {
        try {
            return block()
        } finally {
            this.release()
        }
    }

    suspend fun <T> ReentrantLock.attempt(block: suspend ()->T): T? {
        val attempt = tryLock()
        if (attempt) try {
            return block()
        } finally {
            unlock()
        }
        return null
    }

    suspend fun <T> ReentrantLock.attempt(timeout : Long, timeunits: TimeUnit, block: suspend ()->T): T? {
        val attempt = tryLock(timeout, timeunits)
        if (attempt) try {
            return block()
        } finally {
            unlock()
        }
        return null
    }
}