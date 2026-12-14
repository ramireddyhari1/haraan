package com.haraan.app.ui.matches

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * "Open the create-match wizard" from outside the ActionBoard (e.g. "Play again" on the
 * post-match screen). A StateFlow, not an event, so the request survives until the ActionBoard
 * has composed and can act on it — then it's consumed.
 */
object ActionBoardNav {
    private val _createRequested = MutableStateFlow(false)
    val createRequested: StateFlow<Boolean> = _createRequested

    fun requestCreate() {
        _createRequested.value = true
    }

    fun consumeCreate() {
        _createRequested.value = false
    }

    /** "Open the tournament wizard" — the Pulse "Host a tournament" tile. */
    private val _tournamentRequested = MutableStateFlow(false)
    val tournamentRequested: StateFlow<Boolean> = _tournamentRequested

    fun requestTournament() {
        _tournamentRequested.value = true
    }

    fun consumeTournament() {
        _tournamentRequested.value = false
    }

    /**
     * "Play again" from a result screen: the match to start the wizard from (same sides,
     * squads, format and tier). Read with [takeRematch] when the create request is handled.
     */
    @Volatile private var rematchOf: String? = null

    fun requestRematch(matchId: String) {
        rematchOf = matchId
        _createRequested.value = true
    }

    fun takeRematch(): String? = rematchOf.also { rematchOf = null }

    /** A conversation to open, from a tapped chat notification. 0 = none. */
    private val _chatRequested = MutableStateFlow(0L)
    val chatRequested: StateFlow<Long> = _chatRequested

    fun requestChat(conversationId: Long) {
        _chatRequested.value = conversationId
    }

    fun consumeChat() {
        _chatRequested.value = 0L
    }
}
