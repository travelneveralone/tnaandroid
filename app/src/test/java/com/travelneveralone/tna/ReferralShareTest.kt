package com.travelneveralone.tna

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The referral share text must tell a friend where to get the app and where the code goes (iOS ReferralShareTests). */
class ReferralShareTest {
    @Test fun messageCarriesCodeAndBothStoreLinks() {
        val text = ReferralShare.message("TNA-7C27")
        assertTrue(text.contains("TNA-7C27"))
        assertTrue(text.contains("https://apps.apple.com/app/id6821933616"))
        assertTrue(text.contains("https://play.google.com/store/apps/details?id=com.travelneveralone.android"))
        assertTrue(text.contains("«Ввести код друга»"))
        assertFalse(text.contains("—"))
    }

    @Test fun playLinkCarriesEncodedReferrer() {
        assertEquals(
            "https://play.google.com/store/apps/details?id=com.travelneveralone.android&referrer=ref%3DTNA-7C27",
            ReferralShare.playStoreUrl("TNA-7C27"),
        )
    }
}
