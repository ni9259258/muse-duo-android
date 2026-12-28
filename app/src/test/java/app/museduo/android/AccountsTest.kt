package app.museduo.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AccountsTest {

    @Test
    fun codecRoundTripKeepsNamesWithSpecialCharacters() {
        val accounts = listOf(
            Account("id-1", "工作 账号", 2),
            Account("id-2", "a\tb\nc+d%", 5),
        )
        assertEquals(accounts, AccountCodec.decode(AccountCodec.encode(accounts)))
    }

    @Test
    fun codecHandlesEmptyAndGarbage() {
        assertTrue(AccountCodec.decode(null).isEmpty())
        assertTrue(AccountCodec.decode("").isEmpty())
        assertTrue(AccountCodec.decode("garbage line").isEmpty())
    }

    @Test
    fun newAccountPicksUnusedColorAndUniqueId() {
        val existing = listOf(Account("a", "A", 0), Account("b", "B", 1))
        val created = AccountOps.newAccount(" C ", existing)
        assertEquals("C", created.name)
        assertEquals(2, created.colorIndex)
        assertTrue(created.id.isNotBlank() && created.id != "a" && created.id != "b")
        assertEquals("acct-${created.id}", created.profileName)
    }

    @Test
    fun renameRecolorMoveRemove() {
        var accounts = listOf(
            Account("a", "A", 0), Account("b", "B", 1), Account("c", "C", 2),
        )
        accounts = AccountOps.rename(accounts, "b", " Bee ")
        assertEquals("Bee", accounts[1].name)
        accounts = AccountOps.recolor(accounts, "b", 9)
        assertEquals(1, accounts[1].colorIndex) // 9 mod 8
        accounts = AccountOps.move(accounts, "c", -1)
        assertEquals(listOf("a", "c", "b"), accounts.map { it.id })
        // Edge moves are no-ops.
        assertEquals(accounts, AccountOps.move(accounts, "a", -1))
        assertEquals(accounts, AccountOps.move(accounts, "b", +1))
        accounts = AccountOps.remove(accounts, "c")
        assertEquals(listOf("a", "b"), accounts.map { it.id })
    }

    @Test
    fun activeAfterRemovalPicksNeighbor() {
        val accounts = listOf(
            Account("a", "A", 0), Account("b", "B", 1), Account("c", "C", 2),
        )
        // Deleting a non-active account keeps the active one.
        assertEquals("a", AccountOps.activeAfterRemoval(accounts, "b", "a"))
        // Deleting the active middle account activates the next one.
        assertEquals("c", AccountOps.activeAfterRemoval(accounts, "b", "b"))
        // Deleting the active last account activates the new last one.
        assertEquals("b", AccountOps.activeAfterRemoval(accounts, "c", "c"))
        // Deleting the only account leaves none.
        assertNull(AccountOps.activeAfterRemoval(listOf(accounts[0]), "a", "a"))
    }

    @Test
    fun lruEvictsLeastRecentlyUsedBeyondCapacity() {
        val lru = LruKeepAlive(capacity = 3)
        assertTrue(lru.touch("a").isEmpty())
        assertTrue(lru.touch("b").isEmpty())
        assertTrue(lru.touch("c").isEmpty())
        // Re-touching refreshes recency; nothing evicted.
        assertTrue(lru.touch("a").isEmpty())
        // Adding a fourth evicts b (least recently used).
        assertEquals(listOf("b"), lru.touch("d"))
        assertEquals(listOf("d", "a", "c"), lru.alive())
        lru.forget("a")
        assertEquals(listOf("d", "c"), lru.alive())
    }
}
