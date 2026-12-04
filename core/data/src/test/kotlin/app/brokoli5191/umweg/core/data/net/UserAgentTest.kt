package app.brokoli5191.umweg.core.data.net

import org.junit.Assert.assertEquals
import org.junit.Test

class UserAgentTest {
    @Test
    fun `agent names app, version and repository without scheme`() {
        assertEquals(
            "Umweg/0.1.0 (github.com/owner/repo)",
            userAgent("Umweg", "0.1.0", "https://github.com/owner/repo/"),
        )
    }
}
