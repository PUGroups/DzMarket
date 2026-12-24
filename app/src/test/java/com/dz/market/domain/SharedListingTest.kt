package com.dz.market.domain

import com.dz.market.domain.util.SharedListing
import org.junit.Assert.*
import org.junit.Test

class SharedListingTest {
    @Test fun linkOnly() = assertEquals(SharedListing("https://www.ouedkniss.com/x-d1", "", "", "DZD"), SharedListing.parse(" https://www.ouedkniss.com/x-d1 ", null))
    @Test fun titlePriceAndLink() = assertEquals(
        SharedListing("https://x.dz/1", "Tondeuse kemei 1838", "3100", "DZD"), SharedListing.parse("Tondeuse kemei 1838\n3 100 DA\nhttps://x.dz/1.", null))
    @Test fun subjectWins() = assertEquals("PC", SharedListing.parse("Regarde https://x.dz/1", "PC")!!.title)
    @Test fun empty() = assertNull(SharedListing.parse("  ", null))
}
