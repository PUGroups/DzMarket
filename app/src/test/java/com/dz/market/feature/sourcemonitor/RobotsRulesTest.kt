package com.dz.market.feature.sourcemonitor

import com.dz.market.feature.sourcemonitor.domain.RobotsRules.allows
import org.junit.Assert.*
import org.junit.Test

class RobotsRulesTest {
    @Test fun emptyAllows() = assertTrue(allows("", "/x"))
    @Test fun disallowAll() = assertFalse(allows("User-agent: *\nDisallow: /", "/x"))
    @Test fun emptyDisallowAllows() = assertTrue(allows("User-agent: *\nDisallow:", "/x"))

    @Test fun groupSharedByTwoAgents() =
        assertFalse(allows("User-agent: *\nUser-agent: OtherBot\nDisallow: /private", "/private/a"))

    @Test fun otherAgentsDoNotApply() =
        assertTrue(allows("User-agent: OtherBot\nDisallow: /\n\nUser-agent: *\nDisallow: /admin", "/list"))

    @Test fun ownGroupReplacesWildcard() {
        val r = "User-agent: *\nDisallow: /\n\nUser-agent: dzmarketintelligence\nDisallow: /admin"
        assertTrue(allows(r, "/list")); assertFalse(allows(r, "/admin"))
    }

    @Test fun longestWinsAndAllowWinsTies() {
        val r = "User-agent: *\nDisallow: /shop\nAllow: /shop/public"
        assertTrue(allows(r, "/shop/public/1")); assertFalse(allows(r, "/shop/x"))
        assertTrue(allows("User-agent: *\nDisallow: /a\nAllow: /a", "/a"))
    }

    @Test fun wildcardsAndEndAnchor() {
        val r = "User-agent: *\nDisallow: /*?sort=\nDisallow: /*.pdf$"
        assertFalse(allows(r, "/list?sort=price")); assertTrue(allows(r, "/list?page=2"))
        assertFalse(allows(r, "/a/b.pdf")); assertTrue(allows(r, "/a/b.pdf.html"))
    }
}
