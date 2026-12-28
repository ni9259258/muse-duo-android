package app.museduo.android

import java.net.URLDecoder
import java.net.URLEncoder
import java.util.UUID

/** One user-added account. [id] is a random UUID; it also names the WebView profile. */
data class Account(val id: String, val name: String, val colorIndex: Int) {
    val profileName: String get() = "acct-$id"
}

/**
 * Pure account-list logic + a tiny line-based codec so it can be unit-tested
 * on the JVM without Android or JSON libraries. Only the user's own chosen
 * names/colors/ids are stored; never credentials.
 */
object AccountCodec {
    fun encode(accounts: List<Account>): String =
        accounts.joinToString("\n") { a ->
            listOf(a.id, a.colorIndex.toString(), URLEncoder.encode(a.name, "UTF-8"))
                .joinToString("\t")
        }

    fun decode(raw: String?): List<Account> {
        if (raw.isNullOrBlank()) return emptyList()
        return raw.lineSequence().mapNotNull { line ->
            val parts = line.split("\t")
            if (parts.size != 3 || parts[0].isBlank()) return@mapNotNull null
            val color = parts[1].toIntOrNull() ?: return@mapNotNull null
            val name = runCatching { URLDecoder.decode(parts[2], "UTF-8") }
                .getOrDefault(parts[2])
            Account(parts[0], name, color)
        }.toList()
    }
}

object AccountOps {
    const val COLOR_COUNT = 8

    fun newAccount(name: String, existing: List<Account>): Account {
        val used = existing.map { it.colorIndex }.toSet()
        val color = (0 until COLOR_COUNT).firstOrNull { it !in used }
            ?: (existing.size % COLOR_COUNT)
        return Account(UUID.randomUUID().toString(), name.trim(), color)
    }

    fun rename(accounts: List<Account>, id: String, name: String): List<Account> =
        accounts.map { if (it.id == id) it.copy(name = name.trim()) else it }

    fun recolor(accounts: List<Account>, id: String, colorIndex: Int): List<Account> =
        accounts.map {
            if (it.id == id) it.copy(colorIndex = colorIndex.mod(COLOR_COUNT)) else it
        }

    /** Move [id] by [delta] positions (-1 left, +1 right); no-op at the edges. */
    fun move(accounts: List<Account>, id: String, delta: Int): List<Account> {
        val index = accounts.indexOfFirst { it.id == id }
        if (index < 0) return accounts
        val target = index + delta
        if (target !in accounts.indices) return accounts
        val copy = accounts.toMutableList()
        val item = copy.removeAt(index)
        copy.add(target, item)
        return copy
    }

    fun remove(accounts: List<Account>, id: String): List<Account> =
        accounts.filterNot { it.id == id }

    /** Which account becomes active after [removedId] is deleted. */
    fun activeAfterRemoval(
        accountsBefore: List<Account>,
        removedId: String,
        currentActiveId: String?,
    ): String? {
        if (currentActiveId != removedId) {
            return currentActiveId?.takeIf { id -> accountsBefore.any { it.id == id && it.id != removedId } }
        }
        val remaining = remove(accountsBefore, removedId)
        if (remaining.isEmpty()) return null
        val removedIndex = accountsBefore.indexOfFirst { it.id == removedId }
        return remaining[minOf(removedIndex, remaining.lastIndex)].id
    }
}

/**
 * Keeps at most [capacity] WebViews alive, most-recently-used first. Evicted
 * accounts keep their on-disk profile (cookies/storage), so returning to one
 * restores its signed-in state; only the live page is recreated.
 */
class LruKeepAlive(private val capacity: Int) {
    private val order = ArrayDeque<String>() // front = most recent

    /** Mark [id] as used; returns ids that should now be evicted. */
    fun touch(id: String): List<String> {
        order.remove(id)
        order.addFirst(id)
        val evicted = mutableListOf<String>()
        while (order.size > capacity) evicted.add(order.removeLast())
        return evicted
    }

    fun forget(id: String) {
        order.remove(id)
    }

    fun alive(): List<String> = order.toList()
}
