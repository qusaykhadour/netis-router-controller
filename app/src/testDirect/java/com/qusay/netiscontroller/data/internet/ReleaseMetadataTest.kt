package com.qusay.netiscontroller.data.internet

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReleaseMetadataTest {
    @Test fun versionsAreNumericAndOnlyPublishedStableTagsAreAccepted() {
        assertTrue(isNewerRelease("v2.10.0", "2.9.9"))
        assertTrue(isNewerRelease("v2.1.0", "2.1.0-beta.1"))
        assertFalse(isNewerRelease("v2.1.0", "2.1.0+5"))
        assertFalse(isNewerRelease("v2.0.10", "2.1.0"))
        assertFalse(isNewerRelease("v3.0.0-rc.1", "2.1.0"))
        assertFalse(isNewerRelease("3.00.0", "2.1.0"))
        assertFalse(isNewerRelease("release/fake", "2.1.0"))
    }

    @Test fun parsesNotesButNeverTrustsARemoteBrowserLink() {
        val release = parsePublicRelease("""{"tag_name":"v2.1.0","draft":false,"prerelease":false,"body":"Changes","html_url":"https://example.org/"}""")
        assertNotNull(release)
        requireNotNull(release)
        assertEquals("Changes", release.notes)
        assertEquals("https://github.com/qusaykhadour/netis-router-controller/releases/tag/v2.1.0", release.pageUrl)
        assertEquals(null, parsePublicRelease("""{"tag_name":"v2.1.0","draft":true,"prerelease":false}"""))
        assertEquals(null, parsePublicRelease("""{"tag_name":"v2.1.0","draft":false,"prerelease":true}"""))
        assertEquals(null, parsePublicRelease("""{"tag_name":"v2.1.0","draft":[],"prerelease":false}"""))
        assertEquals(null, parsePublicRelease("not json"))
    }
}
