package com.haraan.app.ui.matches

import androidx.compose.foundation.clickable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import com.haraan.app.data.SquadMember

/**
 * Tap a player anywhere on the match detail screen to open their profile.
 *
 * The tabs only ever have the NAME as the scorer wrote it ("K Chandra Mohan", the crease
 * form "K C.", "Sai kumarreddy*", "REDDY"), so the name is resolved against the two
 * squads. A name that is not one registered player (a guest, a typo, two players sharing
 * a first name) stays plain text: opening the wrong person is worse than opening nobody.
 */
class PlayerLink(
    private val squad: List<SquadMember>,
    private val open: (SquadMember) -> Unit,
) {
    fun memberFor(shown: String): SquadMember? {
        val key = clean(shown)
        if (key.isEmpty()) return null
        val registered = squad.filter { it.id.isNotBlank() && !it.isGuest && it.name.isNotBlank() }
        fun one(list: List<SquadMember>) = list.distinctBy { it.id }.singleOrNull()

        one(registered.filter { clean(it.name).equals(key, ignoreCase = true) })?.let { return it }
        registered.firstOrNull { !it.username.isNullOrBlank() && it.username.trimStart('@').equals(key.trimStart('@'), ignoreCase = true) }
            ?.let { return it }
        // Crease form: "Sandeep V." for "Sandeep Varma".
        val parts = key.split(Regex("\\s+"))
        if (parts.size == 2 && parts[1].trimEnd('.').length == 1) {
            val first = parts[0]; val initial = parts[1].trimEnd('.')
            one(registered.filter { m ->
                val mp = clean(m.name).split(Regex("\\s+"))
                mp.size >= 2 && mp[0].equals(first, true) && mp[1].startsWith(initial, true)
            })?.let { return it }
        }
        // A shortened or extended form of exactly one player's name.
        return one(registered.filter {
            val n = clean(it.name)
            n.startsWith(key, ignoreCase = true) || key.startsWith(n, ignoreCase = true)
        })
    }

    fun open(m: SquadMember) = open.invoke(m)

    private fun clean(s: String) = s.trim()
        .removeSuffix("(c)").removeSuffix("(wk)").removeSuffix("(vc)")
        .trim().trimEnd('*', '†', ' ').trim()
}

val LocalPlayerLink = staticCompositionLocalOf<PlayerLink?> { null }

/** Makes this element open [name]'s profile when tapped, if [name] is a registered player. */
fun Modifier.opensPlayer(name: String?): Modifier = composed {
    val link = LocalPlayerLink.current
    val member = remember(link, name) { if (link == null || name.isNullOrBlank()) null else link.memberFor(name) }
    if (link == null || member == null) this else this.clickable { link.open(member) }
}

/** Same, for a squad member already in hand. */
@Composable
fun Modifier.opensMember(member: SquadMember?): Modifier {
    val link = LocalPlayerLink.current
    return if (link == null || member == null || member.id.isBlank() || member.isGuest) this
    else this.clickable { link.open(member) }
}
