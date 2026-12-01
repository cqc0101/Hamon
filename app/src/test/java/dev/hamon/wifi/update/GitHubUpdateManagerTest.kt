package dev.hamon.wifi.update

import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class GitHubUpdateManagerTest {
    @Test fun semanticVersionOrderIsNumericAndStrict() {
        assertTrue(AppVersion.parse("v0.10.0")!! > AppVersion.parse("0.3.9")!!)
        assertNull(AppVersion.parse("0.4.0-beta"))
        assertNull(AppVersion.parse("999999999999.0.0"))
        assertNull(AppVersion.parse("../3.0.0"))
    }
    private fun release() = JSONObject("""{"tag_name":"v0.4.0","assets":[{"name":"Hamon.apk","size":12000,"digest":"sha256:${"a".repeat(64)}","browser_download_url":"https://github.com/cqc0101/Hamon/releases/download/v0.4.0/Hamon.apk"}]}""")
    @Test fun acceptsOwnReleaseOnlyWithDigestAndBoundedAsset() {
        assertNotNull(GitHubUpdateManager.parseRelease(release()))
        assertNull(GitHubUpdateManager.parseRelease(release().put("prerelease", true)))
        val bad = release()
        bad.getJSONArray("assets").getJSONObject(0).put("browser_download_url", "https://evil.example/Hamon.apk")
        assertNull(GitHubUpdateManager.parseRelease(bad))
        val missing = release()
        missing.getJSONArray("assets").getJSONObject(0).remove("digest")
        assertNull(GitHubUpdateManager.parseRelease(missing))
    }
}
