package com.github.m9w.feature

import com.github.m9w.feature.suspend.SuspendFlow
import kotlinx.coroutines.CancellableContinuation
import kotlinx.coroutines.suspendCancellableCoroutine
import java.io.InterruptedIOException
import java.util.concurrent.atomic.AtomicReference
import kotlin.coroutines.*

@Suppress("unchecked_cast")
object FeatureController {
    fun <T> runCoroutine(scheduler: Scheduler, block: suspend () -> T): Future<T> = FutureImpl(scheduler, block)

    suspend fun waitMs(ms: Long, interruptKey: String) = suspendWithInterrupt {
        object : SuspendFlow<Unit> {
            override fun getFuture(): Future<Unit> = it
            override fun schedule(future: Future<Unit>) = it.scheduler.resumeIn(future, ms, interruptKey)
            override fun toString() = "Wait $ms ms"
        }
    }

    suspend fun <T> waitOnPackage(waitFor: Set<String>, exceptBy: Set<String> = emptySet(), timeout: Long = -1, postExecute: () -> Unit = {}) : T {
        return suspendWithInterrupt {
            val exception = InterruptedIOException("Timeout waiting $waitFor :: $timeout ms")
            object : SuspendFlow<T> {
                override fun getFuture() = it
                override fun schedule(future: Future<T>) {
                    val cancelTimeout = AtomicReference<(()->Unit)?>()
                    val pending = it.scheduler.addPendingFuture(it, waitFor, exceptBy, cancelTimeout)
                    if (timeout > 0) it.scheduler.interruptIn(future, timeout, exception) {
                        it.scheduler.remove(pending)
                    }.let(cancelTimeout::set)
                    postExecute()
                }
                override fun toString() = "Wait $waitFor events, fail on $exceptBy, timeout $timeout ms"
            }
        }
    }

    suspend fun <T> waitEvent(ms: Long, block: ((T)->Unit) -> Unit): T {
        return suspendWithInterrupt {
            val exception = InterruptedException("Wait $ms ms is timeout")
            object : SuspendFlow<T> {
                override fun getFuture() = it as Future<T>
                override fun schedule(future: Future<T>) {
                    val cancelTimeout = if (ms > 0) it.scheduler.interruptIn(future, ms, exception) else null
                    block { result -> cancelTimeout?.invoke(); it.scheduler.schedule { future.resume(result) } }
                }
                override fun toString() = "Wait $ms ms"
            }
        }
    }

    private suspend fun <T> suspendWithInterrupt(reason: (FutureImpl<T>) -> SuspendFlow<T>): T =
        suspendCancellableCoroutine { it.getFuture().apply { interruptReason = reason(this); continuation = it } }

    private fun <T> CancellableContinuation<T>.getFuture(): FutureImpl<T> = (this.context[FutureContext]?.future ?: error("No future in context")) as FutureImpl<T>

    private class FutureImpl<T>(val scheduler: Scheduler, block: suspend () -> T) : Future<T> {
        private var result: Result<T>? = null
        override val isDone: Boolean get() = result != null
        override val hasError: Boolean get() = result?.isFailure == true
        var continuation: CancellableContinuation<T>? = null
        var interruptReason: SuspendFlow<T>? = null

        init {
            block.startCoroutine(Continuation(FutureContext(this)) { run { result = it } })
            if (!isDone) interruptReason?.schedule(this)
        }

        override fun resume(result: T) {
            if (!isDone) continuation?.resume(result)
            if (!isDone) interruptReason?.schedule(this)
        }

        override fun interrupt(t: Throwable) {
            if (!isDone) continuation?.resumeWithException(t)
            if (!isDone) interruptReason?.schedule(this)
        }

        override fun getResult(): T = result?.getOrThrow() ?: throw IllegalStateException("Not completed")
    }

    private class FutureContext(val future: FutureImpl<*>) : AbstractCoroutineContextElement(FutureContext) {
        companion object : CoroutineContext.Key<FutureContext>
    }
}
