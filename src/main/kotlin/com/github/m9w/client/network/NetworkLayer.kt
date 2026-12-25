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
import net.jpountz.lz4.LZ4Factory
import java.io.Closeable
import java.net.InetSocketAddress
import java.net.StandardSocketOptions
import java.nio.channels.AsynchronousByteChannel
import java.nio.channels.AsynchronousSocketChannel
import java.nio.channels.CompletionHandler
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.zip.CRC32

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
            buf.forEachPacket { parsed ->
                if (debugReceive) println(">>${parsed.asJson}")
                handle(parsed)
            }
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
        private val lz4 = LZ4Factory.fastestInstance().safeDecompressor()
        private const val DOB3_MAGIC = 0x444F4233
        val metric: PooledByteBufAllocatorMetric = pool.metric()
        val directUsage: Long get() = metric.usedDirectMemory()
        val heapUsage: Long get() = metric.usedHeapMemory()

        fun ByteBuf.forEachPacket(action: (ProtocolPacket) -> Unit) {
            if (!isDob3(this)) {
                val packet = ProtocolParser.deserialize(this) ?: throw RuntimeException("Parsed object is null")
                action(packet)
                return
            }
            val decompressed = decompressDob3(this)
            try {
                while (decompressed.isReadable) {
                    val length = decompressed.readUnsignedMedium()
                    if (length <= 0 || length > decompressed.readableBytes()) {
                        throw IllegalArgumentException("Invalid DOB3 frame length: $length")
                    }
                    val packet = ProtocolParser.deserialize(decompressed.readSlice(length))
                        ?: throw RuntimeException("Parsed object is null")
                    action(packet)
                }
            } finally {
                decompressed.release()
            }
        }

        private fun isDob3(buffer: ByteBuf): Boolean {
            if (buffer.readableBytes() < 14) return false
            val i = buffer.readerIndex()
            return buffer.getUnsignedShort(i) == 0xFFFF && buffer.getInt(i + 2) == DOB3_MAGIC
        }

        private fun decompressDob3(buffer: ByteBuf): ByteBuf {
            if (buffer.readUnsignedShort() != 0xFFFF) throw IllegalArgumentException("Invalid DOB3 marker")
            if (buffer.readInt() != DOB3_MAGIC) throw IllegalArgumentException("Invalid DOB3 magic")
            val uncompressedSize = buffer.readInt()
            val expectedCrc = buffer.readInt()
            if (uncompressedSize <= 0) throw IllegalArgumentException("Invalid DOB3 size: $uncompressedSize")
            val decompressed = pool.buffer(uncompressedSize, uncompressedSize)
            try {
                val src = buffer.nioBuffer()
                val decoded = lz4.decompress(src, src.position(), src.remaining(), decompressed.nioBuffer(0, uncompressedSize), 0, uncompressedSize)
                if (decoded != uncompressedSize) {
                    throw IllegalArgumentException("DOB3 size mismatch: expected $uncompressedSize got $decoded")
                }
                decompressed.writerIndex(uncompressedSize)
                val crc = CRC32().apply { update(decompressed.nioBuffer(0, uncompressedSize).duplicate()) }.value.toInt()
                if (crc != expectedCrc) throw IllegalArgumentException("DOB3 CRC mismatch")
                return decompressed
            } catch (e: Throwable) {
                decompressed.release()
                throw e
            }
        }
    }
}
