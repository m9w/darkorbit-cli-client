package com.github.m9w.client.network

import com.darkorbit.ProtocolPacket
import com.github.m9w.feature.timePrefix
import com.github.m9w.metaplugins.proxy.ProxyModule
import com.github.m9w.protocol.Factory.asJson
import com.github.m9w.protocol.ProtocolParser
import io.netty.buffer.ByteBuf
import io.netty.buffer.ByteBufUtil
import io.netty.buffer.PooledByteBufAllocator
import io.netty.buffer.PooledByteBufAllocatorMetric
import java.io.Closeable
import java.net.InetSocketAddress
import java.net.StandardSocketOptions
import java.nio.channels.AsynchronousByteChannel
import java.nio.channels.AsynchronousSocketChannel
import java.nio.channels.CompletionHandler
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

class NetworkLayer(
    address: InetSocketAddress,
    proxyModule: ProxyModule? = null,
    val handle: (ProtocolPacket)->Unit = {},
    val onDisconnect: (String) -> Unit
) : Closeable {
    private val client: AsynchronousByteChannel = proxyModule?.performConnect(address)
        ?: AsynchronousSocketChannel.open().setOption(StandardSocketOptions.TCP_NODELAY, true)
            .apply { connect(address).get(5, TimeUnit.SECONDS) }

    private var isDisconnected = AtomicBoolean(false)
    private val lengthBuf: ByteBuf = pool.buffer(3)
    private var isFirst = true

    init {
        runCatching {
            println("[$timePrefix] Connected to ${address.hostName}:${address.port}${if(proxyModule == null) "" else " over $proxyModule"}")
            onRead()
        }.closeOnFail()
    }

    @Synchronized
    fun send(packageObject: ProtocolPacket) {
        if (debugSend) println("<<${packageObject.asJson}")
        val raw = ProtocolParser.serialize(packageObject)
        val buffer = if (!isFirst) pool.buffer(raw.size + 3)
        else { isFirst = false; pool.buffer(raw.size + 4).also { it.writeByte(0) } }
        try {
            client.write(buffer.writeMedium(raw.size).writeBytes(raw).nioBuffer()).get()
        } catch (e: Throwable) {
            close("ERROR $e")
        } finally {
            buffer.release()
        }
    }

    private fun onRead() {
        lengthBuf.clear()
        client.read(lengthBuf.nioBuffer(0, 3), lengthBuf, object : CompletionHandler<Int, ByteBuf> {
            override fun completed(bytesRead: Int, buf: ByteBuf) {
                if (bytesRead == -1) { close("[ERROR] End of read stream"); return }
                buf.writerIndex(buf.writerIndex() + bytesRead)
                if (buf.readableBytes() < 3) {
                    runCatching {
                        client.read(buf.nioBuffer(buf.writerIndex(), 3 - buf.readableBytes()), buf, this)
                    }.closeOnFail()
                    return
                }
                val buffer = pool.buffer(buf.readUnsignedMedium())
                runCatching { readPayload(buffer) }.closeOnFail { buffer.release() }
            }

            override fun failed(e: Throwable, buf: ByteBuf) {
                close("ERROR $e")
            }
        })
    }

    private fun readPayload(payloadBuf: ByteBuf) {
        val dst = payloadBuf.nioBuffer(payloadBuf.writerIndex(), payloadBuf.writableBytes())
        client.read(dst, payloadBuf, object : CompletionHandler<Int, ByteBuf> {
            override fun completed(bytesRead: Int, buf: ByteBuf) {
                if (bytesRead == -1) { close("[ERROR] End of read stream"); return }
                buf.writerIndex(buf.writerIndex() + bytesRead)
                if (buf.readableBytes() < buf.capacity()) {
                    runCatching {
                        client.read(buf.nioBuffer(buf.writerIndex(), buf.writableBytes()), buf, this)
                    }.closeOnFail { buf.release() }
                    return
                }
                try {
                    val parsed = ProtocolParser.deserialize(buf) ?: throw RuntimeException("Parsed object is null")
                    if (debugReceive) println(">>${parsed.asJson}")
                    handle(parsed)
                } catch (e: Throwable) {
                    if (debugReceive) {
                        buf.resetReaderIndex()
                        println("!>Protocol parser cannot parse sequence (${buf.readableBytes()}) ${ByteBufUtil.hexDump(buf).uppercase()} by reason ${e.message}")
                    }
                } finally {
                    buf.release()
                }
                runCatching { onRead() }.closeOnFail()
            }

            override fun failed(e: Throwable, buf: ByteBuf) {
                buf.release()
                close("ERROR $e")
            }
        })
    }

    fun isAlive(): Boolean = try { client.isOpen } catch (_: Exception) { false }

    override fun close() {
        close("Closed as interface")
    }

    fun close(message: String) {
        runCatching { client.close() }
        if (!isDisconnected.getAndSet(true)) {
            lengthBuf.release()
            onDisconnect(message)
        }
    }

    private fun Result<*>.closeOnFail(block: () -> Unit = {}) = onFailure { block(); close("[ERROR] " + it.message) }

    companion object {
        var debugSend = false
        var debugReceive = false
        private val pool = PooledByteBufAllocator(true)
        val metric: PooledByteBufAllocatorMetric = pool.metric()
        val directUsage: Long get() = metric.usedDirectMemory()
        val heapUsage: Long get() = metric.usedHeapMemory()
    }
}
