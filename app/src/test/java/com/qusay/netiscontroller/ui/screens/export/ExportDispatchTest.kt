package com.qusay.netiscontroller.ui.screens.export

import com.qusay.netiscontroller.domain.export.CsvExporter
import com.qusay.netiscontroller.domain.export.ExportData
import com.qusay.netiscontroller.domain.export.ExportOperationRow
import com.qusay.netiscontroller.domain.usage.DateRange
import com.qusay.netiscontroller.platform.ExportFileWriter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.job
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withContext
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.OutputStream
import java.time.ZoneOffset
import java.util.Locale
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit.SECONDS

class ExportDispatchTest {
    private val zone = ZoneOffset.ofHours(3)
    private val locale = Locale.forLanguageTag("ar")
    private val data = ExportData(
        generatedAt = 10L,
        devices = emptyList(),
        usageDaily = emptyList(),
        range = DateRange(0L, 86400000L),
        rangeLabel = "day",
        operations = listOf(
            ExportOperationRow(
                requestedAt = 5L, type = "EDIT", target = "=test,تجربة", maskedNewValue = "***",
                result = "SUCCESS", verifiedReadBack = "ok",
            ),
        ),
        routerModel = "test",
        routerVersion = "1",
    )

    private fun executor() = Executors.newSingleThreadExecutor().asCoroutineDispatcher()

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun defaultDispatchersLeaveMainFreeDuringRenderingAndReturnToMainAfterClose() = runBlocking {
        executor().use { main ->
            Dispatchers.setMain(main)
            try {
                val ui = withContext(Dispatchers.Main) { Thread.currentThread() }
                val rendering = CountDownLatch(1)
                val release = CountDownLatch(1)
                var closed = false
                val result = async(Dispatchers.Main) {
                    assertSame(ui, Thread.currentThread())
                    exportToStream(
                        action = ExportAction.PDF_REPORT, zone = zone, locale = locale,
                        collect = { assertNotSame(ui, Thread.currentThread()); data },
                        renderPdf = { _, _, _ ->
                            assertNotSame(ui, Thread.currentThread())
                            rendering.countDown()
                            check(release.await(10, SECONDS))
                            byteArrayOf(1)
                        },
                        open = {
                            assertNotSame(ui, Thread.currentThread())
                            object : OutputStream() {
                                override fun write(value: Int) = assertNotSame(ui, Thread.currentThread())

                                override fun close() {
                                    assertNotSame(ui, Thread.currentThread())
                                    closed = true
                                }
                            }
                        },
                    )
                    assertSame(ui, Thread.currentThread())
                    assertTrue(closed)
                }
                try {
                    assertTrue("generation did not start", rendering.await(5, SECONDS))
                    val tick = CountDownLatch(1)
                    async(Dispatchers.Main) { tick.countDown() }
                    assertTrue("Main blocked by generation", tick.await(3, SECONDS))
                    assertTrue(result.isActive)
                } finally {
                    release.countDown()
                    result.join()
                }
                result.await()
            } finally {
                Dispatchers.resetMain()
            }
        }
    }

    @Test
    fun slowWriteLeavesCallerResponsiveAndClosesOnIoBeforeReturning() = runBlocking {
        executor().use { caller ->
            executor().use { cpu ->
                executor().use { io ->
                    val uiThread = withContext(caller) { Thread.currentThread() }
                    val cpuThread = withContext(cpu) { Thread.currentThread() }
                    val ioThread = withContext(io) { Thread.currentThread() }
                    val writing = CountDownLatch(1)
                    val release = CountDownLatch(1)
                    val closed = CountDownLatch(1)
                    val result = async(caller) {
                        exportToStream(
                            action = ExportAction.PDF_REPORT, zone = zone, locale = locale,
                            collect = { assertNotSame(uiThread, Thread.currentThread()); data },
                            renderPdf = { _, _, _ ->
                                assertSame(cpuThread, Thread.currentThread())
                                byteArrayOf(7)
                            },
                            open = {
                                assertSame(ioThread, Thread.currentThread())
                                object : OutputStream() {
                                    override fun write(value: Int) {
                                        assertSame(ioThread, Thread.currentThread())
                                        writing.countDown()
                                        check(release.await(10, SECONDS))
                                    }

                                    override fun close() {
                                        assertSame(ioThread, Thread.currentThread())
                                        closed.countDown()
                                    }
                                }
                            },
                            cpu = cpu, io = io,
                        )
                        assertSame(uiThread, Thread.currentThread())
                        assertEquals(0L, closed.count)
                    }
                    try {
                        assertTrue("writer did not start", writing.await(5, SECONDS))
                        val tick = CountDownLatch(1)
                        async(caller) { tick.countDown() }
                        assertTrue("caller blocked by writer", tick.await(3, SECONDS))
                        assertEquals(1L, closed.count)
                        assertTrue(result.isActive)
                    } finally {
                        release.countDown()
                        result.join()
                    }
                    result.await()
                }
            }
        }
    }

    @Test
    fun originalUtf8AndBinaryBytesReachDestinationUnchanged() = runBlocking {
        assertEquals("text/csv", ExportFileWriter.MIME_CSV)
        assertEquals("application/pdf", ExportFileWriter.MIME_PDF)
        val pdf = byteArrayOf(37, 80, 68, 70, 0, -1, -128)
        for (language in listOf(Locale.ENGLISH, locale)) {
            val outputs = mapOf(
                ExportAction.DEVICES_CSV to CsvExporter.devicesCsv(data.devices, zone, language).toByteArray(Charsets.UTF_8),
                ExportAction.USAGE_CSV to CsvExporter.usageCsv(data.usageDaily, zone, language).toByteArray(Charsets.UTF_8),
                ExportAction.OPERATIONS_CSV to CsvExporter.operationsCsv(data.operations, zone, language).toByteArray(Charsets.UTF_8),
                ExportAction.PDF_REPORT to pdf,
            )
            for ((action, expected) in outputs) {
                val out = ByteArrayOutputStream()
                exportToStream(
                    action = action, zone = zone, locale = language, collect = { data }, open = { out },
                    renderPdf = { input, timeZone, selected ->
                        assertSame(data, input)
                        assertEquals(zone, timeZone)
                        assertEquals(language, selected)
                        pdf.copyOf()
                    },
                )
                assertArrayEquals(action.name, expected, out.toByteArray())
            }
        }
    }

    @Test
    fun missingStreamAndProviderFailuresAreNotSuccessAndEveryOpenedStreamClosesOnce() = runBlocking {
        for (stage in listOf("null", "open", "write", "close")) {
            var closes = 0
            val fault = IOException(stage)
            val failure = runCatching {
                exportToStream(
                    action = ExportAction.OPERATIONS_CSV, zone = zone, locale = locale, collect = { data },
                    open = {
                        when (stage) {
                            "null" -> null
                            "open" -> throw fault
                            else -> object : OutputStream() {
                                override fun write(value: Int) {
                                    if (stage == "write") throw fault
                                }

                                override fun close() {
                                    closes++
                                    if (stage == "close") throw fault
                                }
                            }
                        }
                    },
                )
            }.exceptionOrNull()
            assertTrue(stage, failure is IOException)
            if (stage == "null") {
                assertEquals("Unable to open output stream", failure?.message)
            } else {
                // Coroutine stack-trace recovery can copy an IOException with the original as cause.
                assertEquals(stage, failure?.message)
                assertSame(fault, failure?.cause ?: failure)
            }
            assertEquals(if (stage == "null" || stage == "open") 0 else 1, closes)
        }
    }

    @Test
    fun cancellationAtEndOfRenderingNeverOpensDestination() = runBlocking {
        var rendered = false
        var opened = false
        val attempt = async {
            val owner = coroutineContext.job
            exportToStream(
                action = ExportAction.PDF_REPORT, zone = zone, locale = locale, collect = { data },
                renderPdf = { _, _, _ ->
                    rendered = true
                    owner.cancel()
                    byteArrayOf(1)
                },
                open = { opened = true; ByteArrayOutputStream() },
            )
        }
        attempt.join()
        assertTrue(rendered && attempt.isCancelled)
        assertTrue("cancelled export opened destination", !opened)
    }

    @Test
    fun cancellationDuringOpenClosesWithoutWriting() = runBlocking {
        val opening = CountDownLatch(1)
        val release = CountDownLatch(1)
        var writes = 0
        var closes = 0
        executor().use { caller ->
            val job = async(caller) {
                exportToStream(
                    action = ExportAction.DEVICES_CSV, zone = zone, locale = locale, collect = { data },
                    open = {
                        opening.countDown()
                        check(release.await(10, SECONDS))
                        object : OutputStream() {
                            override fun write(value: Int) { writes++ }
                            override fun close() { closes++ }
                        }
                    },
                )
            }
            try {
                assertTrue(opening.await(5, SECONDS))
                job.cancel()
            } finally {
                release.countDown()
                job.cancelAndJoin()
            }
        }
        assertEquals(0, writes)
        assertEquals(1, closes)
    }
}
