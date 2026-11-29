package de.irondrax.terminaler.mobile.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VersionsTest {
    @Test fun vergleich() {
        assertTrue(Versions.compare("1.0.1", "1.0.0") > 0)
        assertTrue(Versions.compare("1.2.10", "1.2.9") > 0)
        assertTrue(Versions.compare("1.0.0-debug", "1.0.1") < 0)
        assertEquals(0, Versions.compare("1.0", "1.0.0"))
    }

    @Test fun `nur Android-Releases mit APK zaehlen`() {
        val json = """
        [
          {"tag_name":"v2.0.0","html_url":"d","assets":[{"name":"Terminaler-Setup-2.0.0.exe","browser_download_url":"x"}]},
          {"tag_name":"android-v1.1.0","html_url":"p1","assets":[{"name":"Terminaler-Mobile-1.1.0.apk","browser_download_url":"apk1"}]},
          {"tag_name":"android-v1.3.0","draft":true,"assets":[{"name":"a.apk","browser_download_url":"apk3"}]},
          {"tag_name":"android-v1.2.0","html_url":"p2","body":"Neu","assets":[{"name":"Terminaler-Mobile-1.2.0.apk","browser_download_url":"apk2"}]},
          {"tag_name":"android-v1.4.0","assets":[]}
        ]
        """
        val r = Versions.newest(json)!!
        assertEquals("1.2.0", r.version)
        assertEquals("apk2", r.apkUrl)
        assertEquals("Neu", r.notes)
        assertNull(Versions.newest("[]"))
    }
}
