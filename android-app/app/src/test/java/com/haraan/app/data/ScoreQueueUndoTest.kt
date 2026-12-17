package com.haraan.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * What one UNDO takes back on the server must be what it takes back on the phone.
 *
 * Match 134 (2026-12-15): UNDO after the next bowler was picked took back the ball on the
 * phone but the bowler change on the server. The re-entered ball was logged twice: a 7-ball
 * over, a phantom wicket, and the server finished a match the scorer was still playing.
 */
class ScoreQueueUndoTest {

    private fun undo(log: List<String>, riders: Set<String>) = ScoreQueue.undoTargets(log, riders)

    @Test
    fun undo_after_the_over_end_bowler_pick_takes_the_bowler_change_and_the_sixth_ball() {
        // ...ball5, ball6 (a step), then the over-end change_bowler rides on ball6.
        val log = listOf("start", "b1", "b2", "b3", "b4", "b5", "b6", "bowl")
        val riders = setOf("start", "bowl")
        assertEquals(listOf("bowl", "b6"), undo(log, riders))
    }

    @Test
    fun undo_of_a_plain_ball_takes_only_that_ball() {
        assertEquals(listOf("b2"), undo(listOf("start", "b1", "b2"), setOf("start")))
    }

    @Test
    fun a_replaced_batter_goes_with_the_ball_before_it() {
        val log = listOf("start", "b1", "wkt", "changeBat")
        assertEquals(listOf("changeBat", "wkt"), undo(log, setOf("start", "changeBat")))
    }

    @Test
    fun a_voluntary_bowler_change_or_swap_is_its_own_step() {
        // The phone pushed an undo step for these, so they are not riders.
        assertEquals(listOf("swap"), undo(listOf("start", "b1", "swap"), setOf("start")))
        assertEquals(listOf("bowlMid"), undo(listOf("start", "b1", "bowlMid"), setOf("start")))
    }

    @Test
    fun the_first_ball_undone_leaves_the_innings_started() {
        assertEquals(listOf("b1"), undo(listOf("start", "b1"), setOf("start")))
    }

    @Test
    fun nothing_left_to_undo_sends_nothing() {
        // Only riders left (the chase's 'start', a swap before the first ball): taking any of
        // them back would undo something the scorer's board still shows.
        assertTrue(undo(listOf("start"), setOf("start")).isEmpty())
        assertTrue(undo(listOf("start", "start2", "swap0"), setOf("start", "start2", "swap0")).isEmpty())
        assertTrue(undo(emptyList(), emptySet()).isEmpty())
    }

    @Test
    fun a_queue_file_from_before_riders_existed_undoes_one_action_like_before() {
        // Older files have no riders: every id is a step.
        assertEquals(listOf("bowl"), undo(listOf("start", "b6", "bowl"), emptySet()))
    }

    @Test
    fun repeated_undos_walk_back_step_by_step() {
        val riders = setOf("start", "bowl")
        var log = listOf("start", "b5", "b6", "bowl", "b7")
        val taken = mutableListOf<List<String>>()
        repeat(3) {
            val t = undo(log, riders)
            taken += t
            log = log.dropLast(t.size)
        }
        assertEquals(listOf(listOf("b7"), listOf("bowl", "b6"), listOf("b5")), taken)
        assertEquals(listOf("start"), log)
    }
}
