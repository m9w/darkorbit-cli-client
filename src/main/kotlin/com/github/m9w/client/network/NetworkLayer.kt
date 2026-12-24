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

    private val isDisconnected = AtomicBoolean(false)
    private val lengthBuf: ByteBuf = pool.buffer(3, 3)
    private var isFirst = true

    init {
        runCatching {
            println("[$timePrefix] Connected to ${address.hostName}:${address.port}${if(proxyModule == null) "" else " over $proxyModule"}")
            onRead()
        }.closeOnFail()
    }

    @Synchronized
    fun send(packageObject: ProtocolPacket) {
        if (isDisconnected.get()) return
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
        if (isDisconnected.get()) return
        lengthBuf.clear()
        runCatching {
            client.read(lengthBuf.nioBuffer(0, 3), lengthBuf, object : CompletionHandler<Int, ByteBuf> {
                override fun completed(bytesRead: Int, buf: ByteBuf) {
                    if (isDisconnected.get()) return
                    if (bytesRead == -1) {
                        close("[ERROR] End of read stream")
                        return
                    }
                    buf.writerIndex(buf.writerIndex() + bytesRead)
                    if (buf.readableBytes() < 3) {
                        runCatching {
                            client.read(buf.nioBuffer(buf.writerIndex(), 3 - buf.readableBytes()), buf, this)
                        }.closeOnFail()
                        return
                    }
                    val size = buf.readUnsignedMedium()
                    val buffer = pool.buffer(size, size)
                    if (size == 0) {
                        completePacket(buffer)
                        return
                    }
                    runCatching { readPayload(buffer) }.closeOnFail { buffer.release() }
                }

                override fun failed(e: Throwable, buf: ByteBuf) {
                    if (isDisconnected.get()) return
                    close("ERROR $e")
                }
            })
        }.closeOnFail()
    }

    private fun readPayload(payloadBuf: ByteBuf) {
        if (isDisconnected.get()) {
            payloadBuf.release()
            return
        }
        val dst = payloadBuf.nioBuffer(payloadBuf.writerIndex(), payloadBuf.writableBytes())
        client.read(dst, payloadBuf, object : CompletionHandler<Int, ByteBuf> {
            override fun completed(bytesRead: Int, buf: ByteBuf) {
                if (isDisconnected.get()) {
                    buf.release()
                    return
                }
                if (bytesRead == -1) {
                    buf.release()
                    close("[ERROR] End of read stream")
                    return
                }
                buf.writerIndex(buf.writerIndex() + bytesRead)
                if (buf.writableBytes() > 0) {
                    runCatching {
                        client.read(buf.nioBuffer(buf.writerIndex(), buf.writableBytes()), buf, this)
                    }.closeOnFail { buf.release() }
                    return
                }
                completePacket(buf)
            }

            override fun failed(e: Throwable, buf: ByteBuf) {
                buf.release()
                close("ERROR $e")
            }
        })
    }

    private fun completePacket(buf: ByteBuf) {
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
        if (!isDisconnected.get()) {
            runCatching { onRead() }.closeOnFail()
        }
    }

    fun isAlive(): Boolean = try { client.isOpen } catch (_: Exception) { false }

    override fun close() {
        close("Closed as interface")
    }

    fun close(message: String) {
        if (!isDisconnected.compareAndSet(false, true)) return
        runCatching { client.close() }
        lengthBuf.release()
        onDisconnect(message)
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
