package ir.meelano.vpn.net

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NetworkCacheTest {
    @Test fun oldLookupCannotRepopulateCacheAfterNetworkChanges() {
        val cache = NetworkCache<String>()
        val old = cache.generation()
        assertTrue(cache.putIfCurrent("host", "old", 100, old))
        cache.clear()
        assertNull(cache.get("host", 1))
        val current = cache.generation()
        assertTrue(cache.putIfCurrent("host", "new", 100, current))
        assertFalse(cache.putIfCurrent("host", "late old", 100, old))
        assertEquals("new", cache.get("host", 1))
    }

    @Test fun entriesExpireAtDeadlineIncludingNegativeResults() {
        val cache = NetworkCache<List<String>>()
        val epoch = cache.generation()
        assertTrue(cache.putIfCurrent("host", emptyList(), 10, epoch))
        assertEquals(emptyList<String>(), cache.get("host", 9))
        assertNull(cache.get("host", 10))
    }
}
