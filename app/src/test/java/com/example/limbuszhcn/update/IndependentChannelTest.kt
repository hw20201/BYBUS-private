package com.example.limbuszhcn.update

import org.junit.Assert.*
import org.junit.Test

class IndependentChannelTest {
    @Test fun onlyPlayIsQueriedAndListingsCannotAuthorizeAFullDownload() {
        assertEquals(listOf(GameUpdateSource.GooglePlay), GameUpdateSource.entries.toList())
        val listing = GameOffer(517, "1.122.1", 1_561_524_440L)
        for (target in listOf(GameDownloadTarget(false, null, null), GameDownloadTarget(false, 514, null),
            GameDownloadTarget(true, 514, 514))) {
            assertFalse(target.accepts(listing))
            assertNull(GameChannelCheck(listing).updateFor(target))
        }
    }

    @Test fun rangeProofRequiresExactEndAndFileLimit() {
        assertEquals(100L..199L,IndependentChannel.checkedRange("bytes 100-199/200"))
        for (range in listOf(null,"bytes 100-198/200","bytes 300-199/200","bytes 0-4294967296/4294967297","bytes 0-2/*")) {
            assertTrue(runCatching { IndependentChannel.checkedRange(range) }.isFailure)
        }
    }
}
