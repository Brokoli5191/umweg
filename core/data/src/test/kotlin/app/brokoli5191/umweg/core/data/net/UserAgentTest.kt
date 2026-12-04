package app.brokoli5191.umweg.core.data.net

import okhttp3.OkHttp
import org.junit.Assert.assertEquals
import org.junit.Test

class UserAgentTest {
    @Test
    fun `agent names app, version, repository URL and library`() {
        assertEquals(
            "Umweg/0.1.0 (https://github.com/owner/repo) okhttp/${OkHttp.VERSION}",
            userAgent("Umweg", "0.1.0", "https://github.com/owner/repo/"),
        )
    }
}
