package com.qusay.netiscontroller.platform

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.supervisorScope
import javax.inject.Inject
import javax.inject.Singleton

/** Process-wide fence for work with a lifetime independent of the foreground screen.
 * Never cancel the periodic schedule or its Worker: only stop this invocation's child.
 */
@Singleton
class LiveWorkGate @Inject constructor() {
    private val owners = mutableSetOf<Any>()
    private val running = mutableSetOf<Job>()

    fun pause(owner: Any): List<Job> {
        val jobs = synchronized(this) {
            owners.add(owner)
            running.toList()
        }
        jobs.forEach { it.cancel() }
        return jobs
    }

    @Synchronized
    fun resume(owner: Any) {
        owners.remove(owner)
    }

    suspend fun <T> whileLive(skipped: T, action: suspend () -> T): T = supervisorScope {
        val task = async(start = CoroutineStart.LAZY) { action() }
        val admitted = synchronized(this@LiveWorkGate) { owners.isEmpty() && running.add(task) }
        if (!admitted) {
            task.cancel()
            return@supervisorScope skipped
        }
        // A cancelled await can finish before its child has closed the transport or left cleanup.
        task.invokeOnCompletion { synchronized(this@LiveWorkGate) { running.remove(task) } }
        try {
            task.await()
        } catch (_: CancellationException) {
            currentCoroutineContext().ensureActive() // Propagate cancellation from the actual caller.
            skipped
        }
    }
}
