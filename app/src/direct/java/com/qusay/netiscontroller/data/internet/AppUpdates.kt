package com.qusay.netiscontroller.data.internet

import android.content.Context
import com.qusay.netiscontroller.BuildConfig
import com.qusay.netiscontroller.platform.AppUpdateNotifier
import com.qusay.netiscontroller.platform.LiveWorkGate
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.Request
import java.io.IOException
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

internal enum class UpdateCheck { Current, Available, Failed, Throttled }

@Singleton
internal class AppUpdates @Inject constructor(
    @ApplicationContext context: Context,
    http: PublicHttpClient,
    private val notifier: AppUpdateNotifier,
    private val workGate: LiveWorkGate,
) {
    private val prefs by lazy { context.getSharedPreferences("app_release_status", Context.MODE_PRIVATE) }
    private val client = http.client.newBuilder().callTimeout(8, TimeUnit.SECONDS).build()
    private val mutex = Mutex()
    private val mutableRelease = MutableStateFlow<PublicRelease?>(null)
    val release = mutableRelease.asStateFlow()

    /** One state owner and lock for startup, manual and periodic requests. */
    suspend fun check(manual: Boolean = false): UpdateCheck = workGate.whileLive(UpdateCheck.Throttled) {
        checkLive(manual)
    }

    private suspend fun checkLive(manual: Boolean): UpdateCheck = withContext(Dispatchers.IO) {
        mutex.withLock {
            mutableRelease.value = cachedRelease()
            val now = System.currentTimeMillis()
            if (!manual && prefs.getString("checked_from", null) == BuildConfig.VERSION_NAME &&
                now - prefs.getLong("attempted_at", 0) in 0L until AUTOMATIC_COOLDOWN_MS
            ) {
                alertIfNew()
                return@withLock UpdateCheck.Throttled
            }
            val latest = try {
                fetch()
            } catch (_: IOException) {
                rememberAttempt(now)
                return@withLock UpdateCheck.Failed
            }
            val next = latest.takeIf { isNewerRelease(it.tag, BuildConfig.VERSION_NAME) }
            prefs.edit().putLong("attempted_at", now).putString("checked_from", BuildConfig.VERSION_NAME)
                .putString("available_tag", next?.tag).putString("available_notes", next?.notes).apply()
            mutableRelease.value = next
            if (next == null) notifier.dismiss() else if (!manual) alertIfNew()
            if (next == null) UpdateCheck.Current else UpdateCheck.Available
        }
    }

    /** Permission may have been granted after a successful check; no network call is necessary. */
    suspend fun notifyIfAllowed() = workGate.whileLive(Unit) {
        withContext(Dispatchers.IO) {
            mutex.withLock {
                mutableRelease.value = cachedRelease()
                alertIfNew()
            }
        }
    }

    private fun rememberAttempt(now: Long) {
        prefs.edit().putLong("attempted_at", now).putString("checked_from", BuildConfig.VERSION_NAME).apply()
    }

    private fun cachedRelease(): PublicRelease? = prefs.getString("available_tag", null)
        ?.takeIf { isNewerRelease(it, BuildConfig.VERSION_NAME) }
        ?.let { PublicRelease(it, prefs.getString("available_notes", null).orEmpty()) }

    private suspend fun alertIfNew() {
        val next = mutableRelease.value ?: return
        val last = prefs.getString("alerted_tag", null)
        if (last != null && !isNewerRelease(next.tag, last)) return
        // A refused permission or disabled channel does not consume this release's notification.
        if (notifier.post(next)) prefs.edit().putString("alerted_tag", next.tag).apply()
    }

    private suspend fun fetch(): PublicRelease {
        val request = Request.Builder().url(LATEST_RELEASE_API)
            .header("Accept", "application/vnd.github+json")
            .header("X-GitHub-Api-Version", "2022-11-28")
            .header("User-Agent", "NetisRouterController/" + BuildConfig.VERSION_NAME)
            .build()
        return client.readResponse(request) { response ->
            if (!response.isSuccessful) throw IOException("GitHub release endpoint unavailable")
            val source = response.body?.source() ?: throw IOException("Missing GitHub release body")
            if (source.request(MAX_RESPONSE_BYTES + 1)) throw IOException("GitHub release response exceeds limit")
            parsePublicRelease(source.readUtf8()) ?: throw IOException("Invalid GitHub release metadata")
        }
    }

    private companion object {
        const val MAX_RESPONSE_BYTES = 512L * 1024
        const val AUTOMATIC_COOLDOWN_MS = 60L * 60 * 1000
    }
}
