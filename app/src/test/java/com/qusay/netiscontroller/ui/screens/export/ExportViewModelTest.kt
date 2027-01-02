package com.qusay.netiscontroller.ui.screens.export

import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class ExportViewModelTest {
    @Test
    fun retryReplacesPreviousSuccessWhileBusyThenAllowsAnotherAttempt() = runBlocking {
        val attempts = ExportAttempts()
        assertNull(attempts.message.value)
        attempts.run { }
        assertEquals(ExportMessage.SAVED, attempts.message.value)

        val release = CompletableDeferred<Unit>()
        val retry = launch(start = CoroutineStart.UNDISPATCHED) {
            attempts.run {
                release.await()
                throw IOException("synthetic write failure")
            }
        }
        assertEquals(ExportMessage.IN_PROGRESS, attempts.message.value)
        release.complete(Unit)
        retry.join()
        assertEquals(ExportMessage.FAILED, attempts.message.value)
        attempts.run { assertEquals(ExportMessage.IN_PROGRESS, attempts.message.value) }
        assertEquals(ExportMessage.SAVED, attempts.message.value)
    }

    @Test
    fun duplicateDoesNotWriteOrPublishAheadOfSlowOwner() = runBlocking {
        val attempts = ExportAttempts()
        val release = CompletableDeferred<Unit>()
        var writes = 0
        val owner = launch(start = CoroutineStart.UNDISPATCHED) {
            attempts.run { release.await(); writes++ }
        }
        val duplicate = launch(start = CoroutineStart.UNDISPATCHED) {
            attempts.run { writes++ }
        }
        assertTrue(duplicate.isCompleted)
        assertEquals(0, writes)
        assertEquals(ExportMessage.IN_PROGRESS, attempts.message.value)
        release.complete(Unit)
        owner.join()
        assertEquals(1, writes)
        assertEquals(ExportMessage.SAVED, attempts.message.value)
    }

    @Test
    fun cancellationExceptionEscapesWithoutFailureOrPreviousSuccess() = runBlocking {
        val attempts = ExportAttempts()
        attempts.run { }
        try {
            attempts.run { throw CancellationException("synthetic cancellation") }
            fail("Cancellation must propagate")
        } catch (_: CancellationException) {
            assertNull(attempts.message.value)
        }
    }

    @Test
    fun cancellationDuringCollectionReleasesOwnerWithoutWriting() = runBlocking {
        val attempts = ExportAttempts()
        val collected = CompletableDeferred<Unit>()
        var wrote = false
        val owner = launch(start = CoroutineStart.UNDISPATCHED) {
            attempts.run { collected.await(); wrote = true }
        }
        assertEquals(ExportMessage.IN_PROGRESS, attempts.message.value)
        owner.cancelAndJoin()
        collected.complete(Unit)
        assertFalse(wrote)
        assertNull(attempts.message.value)
        attempts.run { wrote = true }
        assertTrue(wrote)
        assertEquals(ExportMessage.SAVED, attempts.message.value)
    }

    @Test
    fun cancelledWriterCannotReportALateIoFailure() = runBlocking {
        val attempts = ExportAttempts()
        val release = CompletableDeferred<Unit>()
        var propagated = false
        val owner = launch(start = CoroutineStart.UNDISPATCHED) {
            try {
                attempts.run {
                    withContext(NonCancellable) { release.await() }
                    throw IOException("late writer failure")
                }
            } catch (cancelled: CancellationException) {
                propagated = true
                throw cancelled
            }
        }
        owner.cancel()
        release.complete(Unit)
        owner.join()
        assertTrue(propagated)
        assertNull(attempts.message.value)
    }

    @Test
    fun cancelledWriteKeepsOwnershipUntilReturnAndCannotPublishLateSuccess() = runBlocking {
        val attempts = ExportAttempts()
        val release = CompletableDeferred<Unit>()
        var returned = false
        val owner = launch(start = CoroutineStart.UNDISPATCHED) {
            attempts.run {
                withContext(NonCancellable) { release.await() }
                returned = true
            }
        }
        owner.cancel()
        val duplicate = launch(start = CoroutineStart.UNDISPATCHED) {
            attempts.run { fail("First writer is still active") }
        }
        val ignored = duplicate.isCompleted
        release.complete(Unit)
        owner.join()
        assertTrue(ignored)
        assertTrue(returned)
        assertNull(attempts.message.value)
    }
}
