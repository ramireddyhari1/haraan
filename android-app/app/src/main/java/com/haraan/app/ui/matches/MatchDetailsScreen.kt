package com.haraan.app.ui.matches

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.haraan.app.ui.components.AutoRefresh
import com.haraan.app.ui.matches.tabs.InfoTab
import com.haraan.app.ui.matches.tabs.CommentaryTab
import com.haraan.app.ui.matches.tabs.LiveTab
import com.haraan.app.ui.matches.tabs.InsightsTab
import com.haraan.app.ui.matches.tabs.MvpTab
import com.haraan.app.ui.matches.tabs.ScorecardTab
import com.haraan.app.ui.matches.tabs.SquadsTab
import kotlinx.coroutines.launch

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun MatchDetailsScreen(
    matchId: String,
    joinCode: String = "",
    onOpenScorer: () -> Unit = {},
    onBack: () -> Unit = {},
    /** Opens another match — from the Matches tab of a player profile opened over this one. */
    onOpenMatch: (matchId: String) -> Unit = {},
    /** "Report match" in the ⋮ menu: opens Support chat. */
    onReport: () -> Unit = {},
    /** "Go to tournament" in the ⋮ menu, for a tournament fixture. */
    onOpenTournament: (String) -> Unit = {},
    viewModel: MatchDetailsViewModel = viewModel(),
    modifier: Modifier = Modifier
) {
    val uiState by viewModel.uiState.collectAsState()
    val liveAds by viewModel.liveAds.collectAsState()
    val loadContext = androidx.compose.ui.platform.LocalContext.current
    // Football scorer opened from the detail's "Score" button (creator only). Rendered
    // as a full-screen overlay so the match creator can score an existing match without
    // going back through the create wizard.
    var footballScoring by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    // Same idea for volleyball / basketball / kabaddi / tennis / table tennis.
    var sportScoring by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    val matchRepo = androidx.compose.runtime.remember { com.haraan.app.data.MatchRepository() }
    val detailScope = rememberCoroutineScope()
    // A player tapped on the Squads tab: their profile opens over the match, and back
    // returns to the match where it was.
    var openPlayer by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf<com.haraan.app.data.SquadMember?>(null) }
    // "Gallery" in the ⋮ menu: the camera clips recorded for this match.
    var showClips by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    // "Go live on YouTube" (the scorer): connect a channel, then open the streaming camera.
    var showGoLive by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }

    // Fetch real match data: by share code (private) when present, else by id.
    LaunchedEffect(matchId, joinCode) {
        val token = com.haraan.app.data.TokenStore.getToken(loadContext)
        viewModel.load(id = matchId, code = joinCode, token = token)
    }

    // Realtime push: subscribe to this match's channel while the screen is open, and
    // refetch the instant a "match.updated" arrives — the WebSocket path that makes the
    // score tick up the moment the scorer taps, not on the 12s poll below (kept as a
    // fallback for when the socket is down). Public matches only (a channel needs the id).
    if (matchId.isNotBlank()) {
        androidx.compose.runtime.DisposableEffect(matchId) {
            com.haraan.app.data.RealtimeClient.subscribe("match.$matchId")
            onDispose { com.haraan.app.data.RealtimeClient.unsubscribe("match.$matchId") }
        }
        LaunchedEffect(matchId, joinCode) {
            com.haraan.app.data.MatchRealtimeBus.updates.collect { id ->
                if (id == matchId) {
                    val token = com.haraan.app.data.TokenStore.getToken(loadContext)
                    viewModel.refresh(id = matchId, code = joinCode, token = token)
                }
            }
        }
    }

    // Live auto-refresh — ticks the score every 12s while the match is live, AND re-pulls
    // the instant the viewer returns to the screen / foregrounds the app, so they never
    // stare at a frozen "LIVE" board. Lifecycle-aware: polling fully pauses off-screen
    // (no battery/data drain in the background) and resumes on return. A finished match
    // refreshes once on resume for the final score, then stops hitting the network.
    AutoRefresh(12_000L, true, matchId, joinCode) {
        val s = viewModel.uiState.value
        // Stops only once the match is over: one that hasn't started yet isn't live either,
        // and its viewers stayed on "starts at…" after the first ball was bowled.
        if (s is MatchScreenState.Success && s.data.isFinished) return@AutoRefresh
        val token = com.haraan.app.data.TokenStore.getToken(loadContext)
        viewModel.refresh(id = matchId, code = joinCode, token = token)
    }

    // Live presence — the "X watching" count in the header. Beating IS the membership:
    // the server holds each viewer for a short window, so backgrounding the app (which
    // stops this lifecycle-aware loop), leaving the screen, or losing signal all drop the
    // viewer out on their own, with no goodbye call to miss.
    val watching by viewModel.watching.collectAsState()
    // Whether this viewer may open the audience — the server's answer, from the last beat.
    val canSeeViewers by viewModel.canSeeViewers.collectAsState()
    val viewerList by viewModel.viewers.collectAsState()
    var showViewers by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    // Only a verified viewer gets a callback at all, so the chip is inert for everyone else
    // rather than tappable and then refused.
    val openViewers: (() -> Unit)? = if (canSeeViewers) {
        {
            showViewers = true
            detailScope.launch {
                val tok = com.haraan.app.data.TokenStore.getSignedInToken(loadContext)
                viewModel.loadViewers(id = matchId, code = joinCode, token = tok)
            }
        }
    } else {
        null
    }
    val liveNow = (uiState as? MatchScreenState.Success)?.data?.isLive == true
    // First beat the moment we know the match is live — AutoRefresh's own opening call
    // usually lands while the detail is still loading, when we can't tell yet.
    LaunchedEffect(matchId, joinCode, liveNow) {
        if (liveNow) {
            viewModel.heartbeat(
                id = matchId,
                code = joinCode,
                viewerKey = com.haraan.app.data.InstallId.get(loadContext),
                token = com.haraan.app.data.TokenStore.getSignedInToken(loadContext),
            )
        }
    }
    AutoRefresh(20_000L, true, matchId, joinCode) {
        val s = viewModel.uiState.value
        if (s !is MatchScreenState.Success || !s.data.isLive) return@AutoRefresh
        viewModel.heartbeat(
            id = matchId,
            code = joinCode,
            viewerKey = com.haraan.app.data.InstallId.get(loadContext),
            token = com.haraan.app.data.TokenStore.getSignedInToken(loadContext),
        )
    }

    // Compact "premium" content scale: shrink every dp + sp uniformly so the screen
    // doesn't feel oversized on compact / lower-density devices. Dial via the factor.
    val baseDensity = LocalDensity.current
    // YouTube Live for every sport's screen: the live video, and Go live for the scorer.
    val streamData = (uiState as? MatchScreenState.Success)?.data
    val streamSlot = streamData?.let { d ->
        com.haraan.app.stream.MatchStreamSlot(
            videoId = d.youtubeVideoId,
            channel = d.youtubeChannel,
            goLive = if (matchId.isNotBlank() && d.canScore &&
                (d.isLive || com.haraan.app.stream.LiveStreamEngine.isStreaming(matchId))
            ) ({ showGoLive = true }) else null,
        )
    }
    CompositionLocalProvider(
        com.haraan.app.stream.LocalMatchStream provides streamSlot,
        LocalMatchAds provides MatchAds(liveAds, matchId),
        LocalDensity provides Density(baseDensity.density * 0.90f, baseDensity.fontScale),
        // Brand typeface for every bare Text in the header + all four tabs (they only set
        // size/weight/colour, so the family is inherited from here).
        androidx.compose.material3.LocalTextStyle provides
            androidx.compose.ui.text.TextStyle(fontFamily = com.haraan.app.theme.Poppins)
    ) {
    // Always composed (a reload passing through Loading must not stop the voice).
    val commentaryData = (uiState as? MatchScreenState.Success)?.data
    com.haraan.app.commentary.CommentaryAutoListen(
        matchId = matchId, code = joinCode,
        matchTitle = commentaryData?.let { "${it.team1} vs ${it.team2}" }.orEmpty(),
        onAir = commentaryData?.commentaryOnAir == true,
    )
    when (val state = uiState) {
        is MatchScreenState.Loading -> {
            MatchDetailSkeleton()
        }
        is MatchScreenState.Error -> MatchUnavailable(
            title = "This match didn't load",
            message = state.message,
            onBack = onBack,
            onRetry = {
                detailScope.launch {
                    viewModel.load(id = matchId, code = joinCode, token = com.haraan.app.data.TokenStore.getToken(loadContext))
                }
            },
        )
        is MatchScreenState.Empty -> MatchUnavailable(
            title = "Nothing to show yet",
            message = "This match has no score or line-ups recorded.",
            onBack = onBack,
            onRetry = null,
        )
        // Each new sport gets its OWN detail screen. A volleyball set list, a basketball box
        // score, a kabaddi raid ledger and a tennis scoreboard grid are different objects —
        // one shared "generic match" layout would describe none of them properly. They do
        // share the server-derived board underneath, so all five stay in step.
        is MatchScreenState.Success if state.data.board != null -> {
            val d = state.data
            val b = d.board!!
            val openScorer = { sportScoring = true }
            androidx.compose.runtime.CompositionLocalProvider(
                com.haraan.app.commentary.LocalCommentarySpeaker provides { onDark ->
                    com.haraan.app.commentary.CommentarySpeakerButton(
                        matchId = matchId, code = joinCode, matchTitle = "${d.team1} vs ${d.team2}",
                        onAir = d.commentaryOnAir, by = d.commentaryBy, onDark = onDark,
                    )
                },
            ) {
            when (b.sport.lowercase()) {
                "volleyball" -> VolleyballMatchScreen(d, b, watching, onBack, openScorer, openViewers, modifier, matchId = matchId)
                "basketball" -> BasketballMatchScreen(d, b, watching, onBack, openScorer, openViewers, modifier, matchId = matchId)
                "kabaddi" -> KabaddiMatchScreen(d, b, watching, onBack, openScorer, openViewers, modifier, matchId = matchId)
                "tennis" -> TennisMatchScreen(d, b, watching, onBack, openScorer, openViewers, modifier, matchId = matchId)
                // Badminton serves by the rally and from a service court; table tennis serves in
                // pairs. Same scoring family, different sports — so different screens.
                "badminton" -> BadmintonMatchScreen(d, b, watching, onBack, openScorer, openViewers, modifier, matchId = matchId)
                "table_tennis" ->
                    TableTennisMatchScreen(d, b, watching, onBack, openScorer, openViewers, modifier, matchId = matchId)
                else -> TableTennisMatchScreen(d, b, watching, onBack, openScorer, openViewers, modifier, matchId = matchId)
            }
            }
        }
        is MatchScreenState.Success if state.data.sport.equals("football", ignoreCase = true) -> {
            // Football gets its own screen. The five tabs below are cricket's — Info,
            // Commentary, Live, Scorecard, MVP only mean anything for a ball-by-ball
            // sport, and a football match rendered through them showed a scorecard
            // with every number blank.
            val fd = state.data
            androidx.compose.runtime.CompositionLocalProvider(
                com.haraan.app.commentary.LocalCommentarySpeaker provides { onDark ->
                    com.haraan.app.commentary.CommentarySpeakerButton(
                        matchId = matchId, code = joinCode, matchTitle = "${fd.team1} vs ${fd.team2}",
                        onAir = fd.commentaryOnAir, by = fd.commentaryBy, onDark = onDark,
                    )
                },
            ) {
            FootballMatchScreen(
                state = state.data,
                matchId = matchId,
                watching = watching,
                onBack = onBack,
                onScore = { footballScoring = true },
                onWatchers = openViewers,
                modifier = modifier,
            )
            }
        }
        is MatchScreenState.Success -> {
            // Where to open.
            //
            // A live match opens on Commentary — the feed is the thing still happening. A
            // FINISHED one opens on the Player of the Match, because the first question
            // anybody asks about a match that is over is who won it, and a commentary feed
            // whose newest line is already history is a poor answer to it.
            //
            // Gated on the ranking having someone in it, not merely on the match not being
            // live: a match that has not STARTED is also not live, and landing that on an
            // empty MVP tab would be worse than the feed it replaced. No ball bowled, no
            // ranking, no reason to switch.
            val finished = !state.data.isLive && state.data.mvp.isNotEmpty()
            val pagerState = rememberPagerState(
                initialPage = if (finished) 4 else 1,
                pageCount = { tabsList.size }
            )
            val coroutineScope = rememberCoroutineScope()
            val view = androidx.compose.ui.platform.LocalView.current

            // Tab taps tick immediately (in MatchTabs). Swipes don't, so tick when the pager
            // *settles* on a new page — but skip the settle that a tap itself caused, so a tap
            // isn't felt twice. `tapDriven` is raised by onTabSelected and consumed here.
            var tapDriven by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
            var firstSettle by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(true) }
            // Whether the reader has picked a tab themselves — by tap or by swipe. Once they
            // have, the screen stops choosing for them.
            var readerChoseTab by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
            // Raised while the screen moves the pager itself, so its settle is not mistaken
            // for the reader making a choice.
            var autoDriven by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }

            LaunchedEffect(pagerState.settledPage) {
                if (firstSettle) { firstSettle = false; return@LaunchedEffect }
                if (autoDriven) { autoDriven = false; tapDriven = false; return@LaunchedEffect }
                readerChoseTab = true
                if (tapDriven) tapDriven = false else hapticTick(view)
            }

            // The match ENDING while the screen is open is the same moment, so the page moves
            // then too — but only while the reader is still where the screen put them. Pulling
            // someone off a scorecard they deliberately opened is a bug, not a flourish.
            LaunchedEffect(finished) {
                if (finished && !readerChoseTab && pagerState.currentPage != 4) {
                    autoDriven = true
                    pagerState.animateScrollToPage(4)
                }
            }
            val listState = androidx.compose.foundation.lazy.rememberLazyListState()
            val scrollOffset by androidx.compose.runtime.remember {
                androidx.compose.runtime.derivedStateOf {
                    if (listState.firstVisibleItemIndex == 0) listState.firstVisibleItemScrollOffset else 1000
                }
            }

            // Inset the whole list, not just the header: the tab bar sticks to the list's top,
            // and without this it stuck underneath the clock and battery.
            BoxWithConstraints(modifier = modifier.fillMaxSize().background(CrexColors.Background).statusBarsPadding()) {
                val screenHeight = maxHeight
                // The tab bar's real height (it grows with the font), so a scrolled page ends
                // exactly under it and no strip of the score card is left showing above.
                var tabBarPx by androidx.compose.runtime.remember { androidx.compose.runtime.mutableIntStateOf(0) }
                val tabBar = with(androidx.compose.ui.platform.LocalDensity.current) { tabBarPx.toDp() }
                
                androidx.compose.foundation.lazy.LazyColumn(state = listState, modifier = Modifier.fillMaxSize()) {
                    item {
                        // Hero with parallax offset
                        MatchHeader(
                            state = state.data,
                            watching = watching,
                            scrollOffset = scrollOffset,
                            onScoreClick = onOpenScorer,
                            onBack = onBack,
                            onWatchersClick = openViewers,
                            menu = buildList {
                                val d = state.data
                                add("Refresh" to {
                                    viewModel.refresh(id = matchId, code = joinCode, token = com.haraan.app.data.TokenStore.getToken(loadContext))
                                    android.widget.Toast.makeText(loadContext, "Refreshing…", android.widget.Toast.LENGTH_SHORT).show()
                                })
                                streamSlot?.goLive?.let { add("Go live on YouTube" to it) }
                                if (matchId.isNotBlank()) add("Gallery" to { showClips = true })
                                d.tournament?.let { (tid, _) -> add("Go to tournament" to { onOpenTournament(tid) }) }
                                // A private match (opened by code) has no public page to send.
                                if (matchId.isNotBlank() && joinCode.isBlank()) add("Share match" to {
                                    val url = "https://haraan.app/gamehub/actionboard/match/$matchId"
                                    loadContext.startActivity(
                                        android.content.Intent.createChooser(
                                            android.content.Intent(android.content.Intent.ACTION_SEND).setType("text/plain")
                                                .putExtra(android.content.Intent.EXTRA_TEXT, "${d.team1FullName.ifBlank { d.team1 }} vs ${d.team2FullName.ifBlank { d.team2 }} on Haraan\n$url"),
                                            "Share match"
                                        )
                                    )
                                })
                                add("Report match" to onReport)
                                if (d.inningsCards.isNotEmpty()) add("Download scorecard" to {
                                    detailScope.launch {
                                        val msg = runCatching { downloadScorecard(loadContext, d) }.getOrElse { "Couldn't save the scorecard" }
                                        android.widget.Toast.makeText(loadContext, msg, android.widget.Toast.LENGTH_SHORT).show()
                                    }
                                })
                            },
                            speaker = {
                                com.haraan.app.commentary.CommentarySpeakerButton(
                                    matchId = matchId,
                                    code = joinCode,
                                    matchTitle = "${state.data.team1} vs ${state.data.team2}",
                                    onAir = state.data.commentaryOnAir,
                                    by = state.data.commentaryBy,
                                )
                            },
                        )
                    }

                    // The scorer's YouTube live video, between the score and the tabs.
                    if (state.data.youtubeVideoId.isNotBlank()) {
                        item(key = "youtube-live") { com.haraan.app.stream.MatchStreamPlayer() }
                    }

                    stickyHeader {
                        // Floating Tabs
                        MatchTabs(
                            selectedTabIndex = pagerState.currentPage,
                            liveActive = state.data.isLive,
                            modifier = Modifier.onSizeChanged { tabBarPx = it.height },
                            onTabSelected = { index ->
                                tapDriven = true
                                readerChoseTab = true
                                coroutineScope.launch {
                                    pagerState.animateScrollToPage(index)
                                }
                            }
                        )
                    }

                    item {
                        // Dynamic Pager Content
                        HorizontalPager(
                            state = pagerState,
                            modifier = Modifier.fillMaxWidth().height(screenHeight - tabBar)
                        ) { page ->
                            // Every face on every tab can ask who wears a Pro / Hero frame.
                            com.haraan.app.ui.membership.ProvideMatchMemberTiers(state.data.homeSquad + state.data.awaySquad) {
                              // Any player named on any tab opens their profile (PlayerLink.kt).
                              val squadForLinks = state.data.homeSquad + state.data.awaySquad
                              val playerLink = androidx.compose.runtime.remember(squadForLinks) {
                                  PlayerLink(squadForLinks) { openPlayer = it }
                              }
                              androidx.compose.runtime.CompositionLocalProvider(LocalPlayerLink provides playerLink) {
                                when (page) {
                                    0 -> InfoTab(state = state.data, onOpenSquads = { coroutineScope.launch { pagerState.animateScrollToPage(6) } })
                                    1 -> CommentaryTab(state = state.data)
                                    2 -> LiveTab(state = state.data, ads = liveAds, matchId = matchId)
                                    3 -> ScorecardTab(state = state.data)
                                    4 -> MvpTab(state = state.data, matchId = matchId)
                                    5 -> InsightsTab(matchId = matchId, state = state.data)
                                    6 -> SquadsTab(state = state.data, onOpenPlayer = { openPlayer = it })
                                }
                              }
                            }
                        }
                    }
                }
            }
        }
    }
    }

    // Who is watching — one sheet for every sport, cricket included, because the eye chip
    // means the same thing on all of them.
    if (showViewers) {
        MatchViewersSheet(
            watching = watching,
            viewers = viewerList,
            onDismiss = { showViewers = false; viewModel.clearViewers() },
        )
    }

    // Post-match rewards: every registered player in the squads can reach theirs from here.
    val rewardsState = uiState
    if (rewardsState is MatchScreenState.Success && !footballScoring && !sportScoring) {
        com.haraan.app.ui.rewards.MatchRewardsEntry(matchId = matchId, finished = !rewardsState.data.isLive)
    }

    // The rally / points scorer, hosted the same way football's is. It posts events and
    // re-reads the board the server derives — it never sends a score.
    val boardState = uiState
    if (sportScoring && boardState is MatchScreenState.Success && boardState.data.board != null) {
        val d = boardState.data
        SportScorerScreen(
            matchId = matchId,
            state = d,
            board = d.board!!,
            onEvent = { e ->
                val tok = com.haraan.app.data.TokenStore.getSignedInToken(loadContext)
                val ok = tok != null && matchRepo.recordMatchEvent(
                    token = tok, matchId = matchId, kind = e.kind, side = e.side,
                    playerName = e.player, relatedName = e.related, detail = e.detail,
                ) != null
                if (ok) viewModel.refresh(id = matchId, code = joinCode, token = tok)
                ok
            },
            onUndo = { sequence ->
                val tok = com.haraan.app.data.TokenStore.getSignedInToken(loadContext)
                val ok = tok != null && matchRepo.undoMatchEvent(tok, matchId, sequence = sequence) != null
                if (ok) viewModel.refresh(id = matchId, code = joinCode, token = tok)
                ok
            },
            onSportState = { patch ->
                val tok = com.haraan.app.data.TokenStore.getSignedInToken(loadContext)
                val ok = tok != null && matchRepo.updateSportState(tok, matchId, patch)
                if (ok) viewModel.refresh(id = matchId, code = joinCode, token = tok)
                ok
            },
            onFinish = {
                val tok = com.haraan.app.data.TokenStore.getSignedInToken(loadContext)
                val finished = tok != null && matchRepo.completeMatch(tok, matchId)
                // The scorer's own post-match moment; everyone else in the squads gets a push.
                if (finished) com.haraan.app.data.rewards.RewardsNav.open(matchId)
                finished
            },
            onDone = {
                sportScoring = false
                detailScope.launch {
                    val tok = com.haraan.app.data.TokenStore.getToken(loadContext)
                    viewModel.refresh(id = matchId, code = joinCode, token = tok)
                }
            },
            modifier = Modifier.fillMaxSize(),
        )
    }

    if (showGoLive) {
        val d = (uiState as? MatchScreenState.Success)?.data
        com.haraan.app.stream.GoLiveSheet(
            matchId = matchId,
            matchTitle = d?.let { "${it.team1FullName.ifBlank { it.team1 }} vs ${it.team2FullName.ifBlank { it.team2 }}" }.orEmpty(),
            isPrivate = d?.isPrivate == true || joinCode.isNotBlank(),
            onDismiss = { showGoLive = false },
        )
    }

    if (showClips && matchId.isNotBlank()) {
        MatchClipsSheet(matchId = matchId, onDismiss = { showClips = false })
    }

    // Football scorer overlay — the "Score" button on a football detail opens it here,
    // wired to the same event API as the create-flow scorer. Refreshes the detail on exit.
    val scoringState = uiState
    if (footballScoring && scoringState is MatchScreenState.Success &&
        scoringState.data.sport.equals("football", ignoreCase = true)
    ) {
        val d = scoringState.data
        val fb = d.football ?: FootballState()
        FootballScorerScreen(
            setup = FootballScorerSetup(
                matchId = matchId,
                teamA = d.team1FullName.ifBlank { d.team1 },
                teamB = d.team2FullName.ifBlank { d.team2 },
                formatLabel = d.competition,
                joinCode = joinCode,
                squadA = d.homeSquad,
                squadB = d.awaySquad,
                initialHome = fb.timeline.lastOrNull()?.homeScore ?: 0,
                initialAway = fb.timeline.lastOrNull()?.awayScore ?: 0,
                // Re-opening the scorer carries on from the clock viewers are watching.
                halfLengthMin = fb.clock?.halfLength ?: 45,
                resumeClock = fb.clock?.let { c ->
                    MatchClock(
                        half = c.half,
                        elapsedSec = c.elapsedSecAt(System.currentTimeMillis()),
                        running = c.running,
                        halfLengthMin = c.halfLength,
                    )
                },
                resumePossession = fb.possession?.current,
            ),
            onGoal = { side, player, _, minute, assist ->
                val tok = com.haraan.app.data.TokenStore.getSignedInToken(loadContext)
                if (tok == null) null else matchRepo.recordMatchEvent(tok, matchId, "goal", side, minute, player, relatedName = assist)
            },
            onClock = { clockJson ->
                val tok = com.haraan.app.data.TokenStore.getSignedInToken(loadContext)
                if (tok != null) matchRepo.updateSportState(tok, matchId, org.json.JSONObject().put("clock", clockJson))
            },
            onMarker = { kind, side, minute, note ->
                val tok = com.haraan.app.data.TokenStore.getSignedInToken(loadContext)
                if (tok != null) matchRepo.recordMatchEvent(token = tok, matchId = matchId, kind = kind, side = side, minute = minute, note = note)
            },
            onCard = { side, player, kind, minute ->
                val tok = com.haraan.app.data.TokenStore.getSignedInToken(loadContext)
                if (tok == null) null else matchRepo.recordMatchEvent(tok, matchId, kind, side, minute, player)
            },
            onUndoGoal = { side ->
                val tok = com.haraan.app.data.TokenStore.getSignedInToken(loadContext)
                if (tok == null) null else matchRepo.undoMatchEvent(tok, matchId, side)
            },
            onStat = { kind, side, inc ->
                val tok = com.haraan.app.data.TokenStore.getSignedInToken(loadContext)
                if (tok != null) matchRepo.adjustStat(tok, matchId, kind, side, inc)
            },
            finishMatch = {
                val tok = com.haraan.app.data.TokenStore.getSignedInToken(loadContext)
                if (tok != null && matchRepo.completeMatch(tok, matchId)) {
                    com.haraan.app.data.rewards.RewardsNav.open(matchId)
                }
            },
            onDone = {
                footballScoring = false
                detailScope.launch {
                    val tok = com.haraan.app.data.TokenStore.getToken(loadContext)
                    viewModel.refresh(id = matchId, code = joinCode, token = tok)
                }
            },
            modifier = Modifier.fillMaxSize(),
        )
    }

    openPlayer?.let { member ->
        val pid = member.id
        val players = androidx.compose.runtime.remember { com.haraan.app.data.PlayerRepository() }
        val profiles = androidx.compose.runtime.remember { com.haraan.app.data.ProfileRepository() }
        androidx.activity.compose.BackHandler { openPlayer = null }
        Box(Modifier.fillMaxSize().background(Color.White)) {
            androidx.compose.runtime.key(pid) {
                com.haraan.app.ui.profile.PlayerProfileScreen(
                    onBack = { openPlayer = null },
                    preview = com.haraan.app.ui.profile.ProfilePreview(
                        name = member.name, avatar = member.avatar.ifBlank { null },
                        handle = member.username, place = null,
                    ),
                    fetchProfile = {
                        profiles.fetchPlayer(com.haraan.app.data.TokenStore.getToken(loadContext), pid)
                    },
                    onToggleFollow = { follow ->
                        val t = com.haraan.app.data.TokenStore.getSignedInToken(loadContext)
                        if (t == null) null else players.setFollowing(t, pid, follow)
                    },
                    onSetFeedMuted = { muted ->
                        val t = com.haraan.app.data.TokenStore.getSignedInToken(loadContext)
                        if (t == null) null else players.setFeedMuted(t, pid, muted)
                    },
                    onSetBlocked = { blocked ->
                        val t = com.haraan.app.data.TokenStore.getSignedInToken(loadContext)
                        if (t == null) null else players.setBlocked(t, pid, blocked)
                    },
                    onReport = { reason, details ->
                        val t = com.haraan.app.data.TokenStore.getSignedInToken(loadContext)
                        t != null && players.reportPlayer(t, pid, reason, details)
                    },
                    // A match in their history: this same match just closes the profile;
                    // any other one opens on top, and back comes back here.
                    onOpenMatch = { id ->
                        openPlayer = null
                        if (id != matchId) onOpenMatch(id)
                    },
                    modifier = Modifier.statusBarsPadding(),
                )
            }
        }
    }
}

/**
 * A match that couldn't be shown — said plainly, with a way out and, when it can help, a retry.
 * Replaces a raw red "Error: …" string on a blank white screen.
 */
@Composable
private fun MatchUnavailable(title: String, message: String, onBack: () -> Unit, onRetry: (() -> Unit)?) {
    Box(
        modifier = Modifier.fillMaxSize().background(CrexColors.Background).padding(24.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(title, color = CrexColors.TextPrimary, fontSize = 18.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
            Spacer(Modifier.height(6.dp))
            Text(
                message,
                color = CrexColors.TextSecondary,
                fontSize = 14.sp,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            )
            Spacer(Modifier.height(20.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                androidx.compose.material3.OutlinedButton(onClick = onBack) { Text("Go back") }
                if (onRetry != null) {
                    androidx.compose.material3.Button(onClick = onRetry) { Text("Try again") }
                }
            }
        }
    }
}
