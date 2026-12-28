package app.museduo.android

import app.museduo.android.UrlPolicy.Decision
import org.junit.Assert.assertEquals
import org.junit.Test

class UrlPolicyTest {

    @Test
    fun museStaysInApp() {
        assertEquals(Decision.IN_APP, UrlPolicy.decide("https://muse.ai/"))
        assertEquals(Decision.IN_APP, UrlPolicy.decide("https://www.muse.ai/chat/1"))
        assertEquals(Decision.IN_APP, UrlPolicy.decide("https://agent.meta.ai/"))
    }

    @Test
    fun officialSignInProvidersStayInApp() {
        assertEquals(Decision.IN_APP, UrlPolicy.decide("https://accounts.google.com/o/oauth2/auth"))
        assertEquals(Decision.IN_APP, UrlPolicy.decide("https://appleid.apple.com/auth/authorize"))
        assertEquals(Decision.IN_APP, UrlPolicy.decide("https://login.microsoftonline.com/common/oauth2"))
        assertEquals(Decision.IN_APP, UrlPolicy.decide("https://www.facebook.com/dialog/oauth"))
        assertEquals(Decision.IN_APP, UrlPolicy.decide("https://www.instagram.com/accounts/login/"))
    }

    @Test
    fun lookalikeHostsDoNotStayInApp() {
        assertEquals(Decision.EXTERNAL_BROWSER, UrlPolicy.decide("https://muse.ai.evil.example/"))
        assertEquals(Decision.EXTERNAL_BROWSER, UrlPolicy.decide("https://notmuse.ai/"))
        assertEquals(Decision.EXTERNAL_BROWSER, UrlPolicy.decide("https://accounts.google.com.evil.example/"))
    }

    @Test
    fun ordinaryLinksGoToBrowser() {
        assertEquals(Decision.EXTERNAL_BROWSER, UrlPolicy.decide("https://example.com/page"))
        assertEquals(Decision.EXTERNAL_BROWSER, UrlPolicy.decide("http://muse.ai/"))
    }

    @Test
    fun dangerousSchemesBlocked() {
        assertEquals(Decision.BLOCK, UrlPolicy.decide("file:///etc/passwd"))
        assertEquals(Decision.BLOCK, UrlPolicy.decide("javascript:alert(1)"))
        assertEquals(Decision.BLOCK, UrlPolicy.decide("data:text/html,hi"))
        assertEquals(Decision.BLOCK, UrlPolicy.decide("intent://scan#Intent;scheme=zxing;end"))
        assertEquals(Decision.BLOCK, UrlPolicy.decide(null))
        assertEquals(Decision.BLOCK, UrlPolicy.decide(""))
    }

    @Test
    fun phoneMailSmsGoToSystemApps() {
        assertEquals(Decision.EXTERNAL_APP, UrlPolicy.decide("tel:+123"))
        assertEquals(Decision.EXTERNAL_APP, UrlPolicy.decide("mailto:a@b.example"))
    }
}
