package org.siloserver.silo.kids.device

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class KidsUpdaterTest {
    private fun release(tag: String, vararg assets: String, draft: Boolean = false, prerelease: Boolean = false) = """
        {"tag_name":"$tag","draft":$draft,"prerelease":$prerelease,"name":"x","assets":[${
        assets.joinToString(",") { """{"name":"$it","size":33000000,"browser_download_url":"https://example.test/$it","state":"uploaded"}""" }
    }]}
    """.trimIndent()

    private fun list(vararg releases: String) = releases.joinToString(",", "[", "]")

    @Test
    fun picksTheNewestKidsReleaseAboveTheInstalledOne() {
        val body = list(
            release("kids-v0.6.0", "silo-kids-0.6.0-493400.apk"),
            release("kids-v0.7.0", "silo-kids-0.7.0-493500.apk", "notes.txt"),
            release("v2.1.0", "silo-kids-9.9.9-999999.apk"),
        )
        val found = KidsUpdater.newestRelease(body, installedCode = 493395)
        assertEquals("0.7.0", found?.versionName)
        assertEquals(493500L, found?.versionCode)
        assertEquals("https://example.test/silo-kids-0.7.0-493500.apk", found?.apkUrl)
        assertEquals(33000000L, found?.sizeBytes)
    }

    @Test
    fun ignoresDraftsPrereleasesAndOtherFiles() {
        val body = list(
            release("kids-v0.8.0", "silo-kids-0.8.0-493600.apk", draft = true),
            release("kids-v0.9.0", "silo-kids-0.9.0-493700.apk", prerelease = true),
            release("kids-v1.0.0", "silo-kids.apk", "silo-kids-1.0.0-493800.apk.sha256"),
        )
        assertNull(KidsUpdater.newestRelease(body, installedCode = 493395))
    }

    @Test
    fun offersNothingWhenAlreadyNewest() {
        val body = list(release("kids-v0.6.0", "silo-kids-0.6.0-493400.apk"))
        assertNull(KidsUpdater.newestRelease(body, installedCode = 493400))
        assertNull(KidsUpdater.newestRelease("[]", installedCode = 1))
    }
}
