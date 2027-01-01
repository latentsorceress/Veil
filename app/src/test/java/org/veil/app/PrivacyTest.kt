package org.veil.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Privacy decides what is blocked, what stays in the app and how links are cleaned, so it is tested on plain strings. */
class PrivacyTest {

    @Test fun hostMatchesExactAndSubdomains() {
        assertTrue(Privacy.hostMatches("facebook.com", "facebook.com"))
        assertTrue(Privacy.hostMatches("m.facebook.com", "facebook.com"))
        assertFalse(Privacy.hostMatches("evilfacebook.com", "facebook.com"))
        assertFalse(Privacy.hostMatches("facebook.com.evil.example", "facebook.com"))
        assertFalse(Privacy.hostMatches(null, "facebook.com"))
    }

    @Test fun ownHostsStayInApp() {
        assertTrue(Privacy.isOwnHost("m.facebook.com"))
        assertTrue(Privacy.isOwnHost("www.messenger.com"))
        assertTrue(Privacy.isOwnHost("scontent.xx.fbcdn.net"))
        assertFalse(Privacy.isOwnHost("example.com"))
        assertFalse(Privacy.isOwnHost("notfacebook.com"))
    }

    @Test fun trackerHostsAreBlocked() {
        for (h in listOf("connect.facebook.net", "pixel.facebook.com", "www.google-analytics.com", "stats.g.doubleclick.net", "www.googletagmanager.com"))
            assertTrue(h, Privacy.isBlocked(h, "/"))
        assertFalse(Privacy.isBlocked("m.facebook.com", "/"))
        assertFalse(Privacy.isBlocked("example.com", "/tr"))
    }

    @Test fun facebookTrackingPathsAreBlockedOnlyOnFacebook() {
        assertTrue(Privacy.isBlocked("www.facebook.com", "/tr"))
        assertTrue(Privacy.isBlocked("m.facebook.com", "/tr/"))
        assertTrue(Privacy.isBlocked("www.facebook.com", "/impression.php"))
        assertFalse(Privacy.isBlocked("www.facebook.com", "/transactions"))
    }

    @Test fun messengerDetection() {
        assertTrue(Privacy.isMessenger("www.messenger.com", "/t/123"))
        assertTrue(Privacy.isMessenger("m.facebook.com", "/messages"))
        assertTrue(Privacy.isMessenger("www.facebook.com", "/messages/t/123"))
        assertTrue(Privacy.isMessenger("www.facebook.com", "/messenger/rooms"))
        assertFalse(Privacy.isMessenger("www.facebook.com", "/messages-old"))
        assertFalse(Privacy.isMessenger("www.facebook.com", "/home"))
        assertFalse(Privacy.isMessenger("example.com", "/messages"))
    }

    @Test fun messengerAddressesMoveToFacebookMessages() {
        val home = "https://www.facebook.com/messages/"
        assertEquals(home, Privacy.messagesUrl("www.messenger.com", "/"))
        assertEquals(home, Privacy.messagesUrl("messenger.com", null))
        assertEquals(home + "t/123", Privacy.messagesUrl("www.messenger.com", "/t/123"))
        assertEquals(home + "e2ee/t/123/", Privacy.messagesUrl("www.messenger.com", "/e2ee/t/123/"))
        assertEquals(home + "t/123", Privacy.messagesUrl("m.facebook.com", "/messages/t/123"))
        assertEquals(home, Privacy.messagesUrl("m.facebook.com", "/messages/read/"))
        assertNull(Privacy.messagesUrl("www.facebook.com", "/messages/t/123"))
        assertNull(Privacy.messagesUrl("m.facebook.com", "/home"))
        assertNull(Privacy.messagesUrl("example.com", "/messages/"))
    }

    @Test fun notificationTextIgnoresReadStateAndAge() {
        val new = NotificationText.key(NotificationText.clean("Unread Ann commented on your post. 59m"))
        assertEquals(new, NotificationText.key(NotificationText.clean("Ann commented on your post. 1h")))
        assertEquals("Hi there", NotificationText.clean("Unread message: Hi  there"))
        assertFalse(new == NotificationText.key(NotificationText.clean("Bob commented on your post. 1h")))
    }

    @Test fun appPromptDestinations() {
        assertTrue(Privacy.isAppPrompt("market", null, null))
        assertTrue(Privacy.isAppPrompt("intent", "anything", "/"))
        assertTrue(Privacy.isAppPrompt("fb", "profile", null))
        assertTrue(Privacy.isAppPrompt("https", "play.google.com", "/store/apps/details"))
        assertTrue(Privacy.isAppPrompt("https", "apps.apple.com", "/app/id1"))
        assertTrue(Privacy.isAppPrompt("https", "abc.onelink.me", "/x"))
        assertFalse(Privacy.isAppPrompt("https", "play.google.com", "/about"))
        assertFalse(Privacy.isAppPrompt("https", "m.facebook.com", "/home"))
    }

    @Test fun redirectWrapperIsUnwrappedOnlyOnWrapperHosts() {
        assertEquals("https://example.com/a", Privacy.redirectTarget("l.facebook.com", "/l.php", "https://example.com/a"))
        assertEquals("https://example.com/a", Privacy.redirectTarget("lm.facebook.com", "/l.php", "https://example.com/a"))
        assertNull(Privacy.redirectTarget("l.facebook.com", "/other", "https://example.com/a"))
        assertNull(Privacy.redirectTarget("evil.example", "/l.php", "https://example.com/a"))
        assertNull(Privacy.redirectTarget("l.facebook.com", "/l.php", null))
    }

    @Test fun trackingParametersAreRemoved() {
        val params = listOf("id" to "7", "fbclid" to "abc", "utm_source" to "x", "q" to "hello", "q" to "again")
        assertEquals(listOf("id" to "7", "q" to "hello", "q" to "again"), Privacy.withoutTracking(params))
    }

    @Test fun cleanLinksAreLeftAlone() {
        assertNull(Privacy.withoutTracking(listOf("id" to "7", "q" to "hello")))
        assertNull(Privacy.withoutTracking(emptyList()))
    }
}
