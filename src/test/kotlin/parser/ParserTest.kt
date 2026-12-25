package parser

import com.github.m9w.client.network.NetworkLayer.Companion.forEachPacket
import com.github.m9w.protocol.Factory.asJson
import io.netty.buffer.Unpooled
import org.junit.jupiter.api.BeforeAll
import org.junit.jupiter.api.Test
import java.io.File
import kotlin.test.assertTrue

class ParserTest {
    companion object {
        private val maskFile = """dump-\d{4}-\d{2}-\d{2}_\d{2}-\d{2}-\d{2}\.jsonl""".toRegex()
        private val maskLine = """\{"IN":\s+\d+, "size":\s+\d+, "data": "([A-F0-9]*)", "reason": ".*"}""".toRegex()
        var packages: Set<String> = emptySet()

        @BeforeAll
        @JvmStatic
        fun init() {
            packages = File(".").listFiles()
                ?.asSequence()
                ?.filter { it.isFile && it.name.matches(maskFile) }
                ?.flatMap { file ->
                    file.useLines { lines ->
                        lines.mapNotNull { line ->
                            maskLine.find(line)?.groupValues?.get(1)
                        }.toList()
                    }
                }
                ?.toSet()
                ?: emptySet()
        }
    }

    @Test
    fun parseBroken() {
        assertTrue(packages.isNotEmpty(), "No broken packages found in dump-*.jsonl")
        var parsed = 0
        packages.forEach {
            Unpooled.wrappedBuffer(it.hexToByteArray()).forEachPacket { packet ->
                parsed++
                println(packet.asJson)
            }
        }
        assertTrue(parsed > 0, "No packets were parsed from DOB3 dumps")
    }
}
