package com.haraan.app

import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.ui.NavDisplay
import com.haraan.app.data.TokenStore
import com.haraan.app.ui.main.EventDetailScreen
import com.haraan.app.ui.main.MainScreen
import com.haraan.app.ui.main.OrderSummaryScreen
import com.haraan.app.ui.main.PriceChartScreen
import com.haraan.app.ui.main.SupportChatScreen
import com.haraan.app.ui.main.VenueDetailScreen
import com.haraan.app.ui.matches.MatchDetailsScreen
import com.haraan.app.ui.matches.ScoringScreen

/**
 * Pops [entry] only while it is still the top of the stack, and never the root.
 *
 * NavDisplay throws "NavDisplay backstack cannot be empty" if the list ever empties.
 * A screen stays composed (and its close button stays clickable) while it animates out,
 * so a double tap on a close/back button — or a screen calling onClose twice — used to
 * run removeLastOrNull() a second time and pop Main, crashing the app (Play 1.0.92).
 * Tying the pop to the entry also stops a stale second tap from closing the screen below.
 * Returns true if it popped.
 */
internal fun MutableList<NavKey>.popEntry(entry: NavKey): Boolean {
  if (size <= 1 || lastOrNull() != entry) return false
  removeAt(lastIndex)
  return true
}

@Composable
fun MainNavigation() {
  val backStack = rememberNavBackStack(Main)

  // Any screen can ask for the plans (account card, a locked feature, a refused gate).
  LaunchedEffect(backStack) {
    com.haraan.app.data.membership.MembershipNav.requests.collect {
      if (backStack.lastOrNull() != Membership) backStack.add(Membership)
    }
  }
  // Post-match rewards: the scorer finishing, a reward push, the match page, or deep link.
  LaunchedEffect(backStack) {
    com.haraan.app.data.rewards.RewardsNav.requests.collect { matchId ->
      val key = MatchRewardsKey(matchId)
      if (backStack.lastOrNull() != key) backStack.add(key)
    }
  }
  /*
   * Deep links that open a PUSHED screen — a shared haraan.app link to one event, venue
   * or match, a tapped reward push, a membership link. Handled here because only this
   * composable owns the back stack; the tab-level targets (Events, GameHub, the inbox, a
   * chat) are MainAppContainer's, and the two halves deliberately do not overlap:
   * whoever acts on a link is also the one that consumes it.
   *
   * Event and venue detail screens take display data, not just an id, so those two load
   * the entity first and fall back to the matching tab if it has gone (unpublished event,
   * deleted venue) rather than pushing a page with a blank header.
   */
  LaunchedEffect(backStack) {
    com.haraan.app.push.DeepLinkState.pending.collect { link ->
      val target = com.haraan.app.push.DeepLinks.parse(link ?: return@collect) ?: return@collect
      fun push(key: NavKey) {
        if (backStack.lastOrNull() != key) backStack.add(key)
      }
      // Consume before any network call: a slow load must not leave the link pending,
      // where a recomposition would act on it twice.
      fun take() = com.haraan.app.push.DeepLinkState.consume()
      when (target) {
        is com.haraan.app.push.DeepLinkTarget.MatchRewards -> {
          take(); push(MatchRewardsKey(target.matchId))
        }
        is com.haraan.app.push.DeepLinkTarget.Match -> {
          take(); push(MatchDetails(id = target.matchId))
        }
        com.haraan.app.push.DeepLinkTarget.Membership -> {
          take(); push(Membership)
        }
        com.haraan.app.push.DeepLinkTarget.Support -> {
          take(); push(SupportChat)
        }
        is com.haraan.app.push.DeepLinkTarget.Event -> {
          take()
          val card = runCatching {
            com.haraan.app.data.EventRepository().getEventCard(target.eventId)
          }.getOrNull()
          if (card == null) {
            // Gone or unpublished: land on the events list instead of a dead page.
            com.haraan.app.push.DeepLinkState.set("haraan://events")
          } else {
            push(
              EventDetail(
                id = card.id,
                title = card.title,
                date = card.date,
                venue = card.venue,
                price = card.price,
                category = card.category,
                imageUrl = card.imageUrl,
                // The real description, notes and organiser come from the detail call
                // the screen makes itself; nothing to seed here.
              )
            )
          }
        }
        is com.haraan.app.push.DeepLinkTarget.Venue -> {
          take()
          val venue = runCatching {
            com.haraan.app.data.VenueRepository().getVenueDetail(target.venueId)
          }.getOrNull()
          if (venue == null) {
            com.haraan.app.push.DeepLinkState.set("haraan://gamehub")
          } else {
            push(
              VenueDetail(
                id = venue.id,
                title = venue.name,
                location = venue.location,
                rating = venue.rating,
                category = venue.category,
                price = venue.price,
                imageUrl = venue.images.firstOrNull().orEmpty(),
              )
            )
          }
        }
        else -> Unit // tab-level target: MainAppContainer's to route and consume
      }
    }
  }
  LaunchedEffect(backStack) {
    com.haraan.app.data.membership.MembershipNav.sportRequests.collect {
      if (backStack.lastOrNull() != InsightSportsPicker) backStack.add(InsightSportsPicker)
    }
  }

  NavDisplay(
    backStack = backStack,
    onBack = { if (backStack.size > 1) backStack.removeAt(backStack.lastIndex) },
    entryProvider =
      entryProvider {
        entry<Main> {
          MainScreen(onItemClick = { navKey -> backStack.add(navKey) }, modifier = Modifier.safeDrawingPadding().padding(16.dp))
        }
        entry<EventDetail> { event ->
          val ctx = LocalContext.current
          EventDetailScreen(
            event = event,
            onBack = { backStack.popEntry(event) },
            // Checkout requires a real account. Guests (and "skipped" browsers) are
            // sent through the login wall first, then continue to the same order.
            onCheckout = { order ->
              if (TokenStore.isSignedIn(TokenStore.getToken(ctx))) {
                backStack.add(order)
              } else {
                backStack.add(LoginGate(order))
              }
            }
          )
        }
        entry<LoginGate> { gate ->
          val ctx = LocalContext.current
          com.haraan.app.ui.LoginRoute(
            // Cancel / "Skip" → abandon checkout, back to the event (no order).
            onSkipClick = { backStack.popEntry(gate) },
            // Signed in → persist the session, then drop the login screen and
            // continue to the pending order (OrderSummary reads the saved token).
            onLoginSuccess = { token ->
              TokenStore.saveToken(ctx, token)
              com.haraan.app.push.PushRegistrar.syncToken(ctx)
              // The roster is filled in lazily from the profile screen
              // (adoptExistingSessionIfNeeded) rather than here: this is the checkout
              // login wall, and blocking a ticket purchase on a profile fetch that only
              // the account switcher needs would be the wrong trade.
              if (backStack.popEntry(gate)) backStack.add(gate.pendingOrder)
            }
          )
        }
        entry<OrderSummary> { order ->
          OrderSummaryScreen(
            order = order,
            onBack = { backStack.popEntry(order) },
            onRequireSignIn = {
              if (backStack.popEntry(order)) backStack.add(LoginGate(order))
            }
          )
        }
        entry<MatchDetails> { match ->
          MatchDetailsScreen(
            matchId = match.id,
            joinCode = match.code,
            onOpenScorer = { backStack.add(Scoring(match.id, match.code)) },
            onBack = { backStack.popEntry(match) },
            onOpenMatch = { id -> backStack.add(MatchDetails(id = id)) },
            onReport = { backStack.add(SupportChat) },
            onOpenTournament = { id -> backStack.add(TournamentDetails(id)) },
          )
        }
        entry<TournamentDetails> { t ->
          com.haraan.app.ui.tournaments.TournamentDetailScreen(
            tournamentId = t.id,
            onBack = { backStack.popEntry(t) },
            onOpenMatch = { id -> backStack.add(MatchDetails(id = id)) },
          )
        }
        entry<Scoring> { s ->
          ScoringScreen(matchId = s.id, code = s.code, onBack = { backStack.popEntry(s) })
        }
        entry<SupportChat> {
          val ctx = LocalContext.current
          SupportChatScreen(
            token = TokenStore.getToken(ctx) ?: "",
            onClose = { backStack.popEntry(SupportChat) }
          )
        }
        entry<VenueDetail> { venue ->
          VenueDetailScreen(
            venue = venue,
            onBack = { backStack.popEntry(venue) },
            onOpenPriceChart = { backStack.add(PriceChart(venue.id)) }
          )
        }
        entry<PriceChart> { pc ->
          PriceChartScreen(venueId = pc.venueId, onBack = { backStack.popEntry(pc) })
        }
        entry<Membership> {
          com.haraan.app.ui.membership.MembershipScreen(
            onClose = { backStack.popEntry(Membership) },
            onSignIn = { backStack.add(MembershipSignIn) },
          )
        }
        entry<MatchRewardsKey> { key ->
          com.haraan.app.ui.rewards.PostMatchRewardsScreen(
            matchId = key.matchId,
            onClose = { backStack.popEntry(key) },
            // Play again / Book a turf land on the home screen (the ActionBoard wizard,
            // Pulse), so everything stacked over it goes, the match screen included.
            // Never pops the root.
            onGoHome = {
              while (backStack.size > 1) backStack.removeAt(backStack.lastIndex)
            },
          )
        }
        entry<InsightSportsPicker> {
          com.haraan.app.ui.membership.InsightSportsScreen(onClose = { backStack.popEntry(InsightSportsPicker) })
        }
        entry<MembershipSignIn> {
          val ctx = LocalContext.current
          com.haraan.app.ui.LoginRoute(
            onSkipClick = { backStack.popEntry(MembershipSignIn) },
            onLoginSuccess = { token ->
              TokenStore.saveToken(ctx, token)
              com.haraan.app.push.PushRegistrar.syncToken(ctx)
              // Back to the plans, which reload as the signed-in member.
              backStack.popEntry(MembershipSignIn)
            }
          )
        }
      },
  )
}
