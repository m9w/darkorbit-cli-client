package scheduler

import com.github.m9w.Launcher
import com.github.m9w.client.auth.StaticAuthenticationProvider
import com.github.m9w.context.context
import com.github.m9w.feature.Scheduler
import com.github.m9w.feature.annotations.OnEvent
import com.github.m9w.feature.annotations.SystemEvents
import com.github.m9w.feature.waitMs
import com.github.m9w.feature.waitOnEvent
import com.github.m9w.plugins.DiagnosticMarker
import com.github.m9w.plugins.Loader
import org.junit.jupiter.api.Test
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

class SchedulerAsyncEventTest {
    val logs = mutableListOf<DiagnosticMarker>()

    @Test
    fun test_completion() {
        val modules = listOf(Scheduler::class, TestModule::class).mapNotNull { Loader.dynamicModuleBuilder(it, logs) }
        Launcher.run(modules, StaticAuthenticationProvider(0,"", "", 0)).join()
    }

    @Test
    fun test_timeout() {
        val modules = listOf(Scheduler::class, TestModule2::class).mapNotNull { Loader.dynamicModuleBuilder(it, logs) }
        Launcher.run(modules, StaticAuthenticationProvider(0,"", "", 0)).join()
    }

    class TestModule2 : TestModule(1000)

    open class TestModule(val timeout: Long = 15000) {
        val s: Scheduler by context
        val e: ExecutorService = Executors.newSingleThreadExecutor { Thread(it, "External").apply { isDaemon = true } }
        val name: String get() = Thread.currentThread().name
        var start = System.currentTimeMillis()
        val timePrefix: Long get() = System.currentTimeMillis() - start.also{start = System.currentTimeMillis()}

        @OnEvent(SystemEvents.ON_AUTH_SELECT_EVENT)
        suspend fun auth() {
            try {
                println("[+$timePrefix ms] [$name] Event entry")
                waitMs(1000)
                println("[+$timePrefix ms] [$name] Event after 1s delay")
                val out = waitOnEvent(timeout) {
                    e.submit {
                        println("[+$timePrefix ms] [$name] Run task in thread")
                        Thread.sleep(5000)
                        println("[+$timePrefix ms] [$name] 5s task completed")
                        it(100)
                        println("[+$timePrefix ms] [$name] Result returned")
                    }
                }
                println("[+$timePrefix ms] [$name] Result $out")
                waitMs(1000)
                println("[+$timePrefix ms] [$name] Post dealy 1s end")
            } catch (e: InterruptedException) {
                println("[+$timePrefix ms] [$name] $e")
            } finally {
                s.close()
            }
        }
    }
}