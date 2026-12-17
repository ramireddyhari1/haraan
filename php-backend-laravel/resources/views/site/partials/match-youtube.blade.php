{{--
    The scorer's YouTube Live stream on the website's match page, as the app shows it: a 16:9
    player under the scoreboard and one line naming the channel, with a way out to YouTube.

    Shown only while the stream is live (YouTubeLive::publicState). The live page refreshes
    itself on every ball; the element carries data-yt-keep="{videoId}" so that refresh
    (HaraanCommentary.refresh, partials/match-commentary) updates everything around it instead
    of restarting the video. Nothing autoplays: the visitor presses play.

    Used by the cricket match page and the other sports' page (sport-match).
    Expects: $stream (['live' => bool, 'videoId' => ?string, 'watchUrl' => ?string, 'channel' => ?string]).
--}}
@php
    $ytId = is_array($stream ?? null) && !empty($stream['live']) ? (string) ($stream['videoId'] ?? '') : '';
    $ytOk = preg_match('/^[A-Za-z0-9_-]{6,20}$/', $ytId) === 1;
@endphp
@if($ytOk)
<style>
.myt { margin: 8px 0 0; background: #000; border-radius: 16px; overflow: hidden; }
.myt-frame { position: relative; aspect-ratio: 16 / 9; background: #000; }
.myt-frame iframe { position: absolute; inset: 0; width: 100%; height: 100%; border: 0; }
.myt-row { display: flex; align-items: center; gap: 8px; padding: 9px 14px; color: #fff; font-size: 13px; }
.myt-dot { width: 7px; height: 7px; border-radius: 50%; background: #EF4444; flex: 0 0 auto; }
.myt-who { flex: 1; min-width: 0; font-weight: 700; white-space: nowrap; overflow: hidden; text-overflow: ellipsis; }
.myt-out { color: rgba(255,255,255,.75); text-decoration: none; font-weight: 600; white-space: nowrap; }
.myt-out:hover { color: #fff; }
</style>
<section class="myt" data-yt-keep="{{ $ytId }}" aria-label="Live video">
    <div class="myt-frame">
        <iframe src="https://www.youtube-nocookie.com/embed/{{ $ytId }}?playsinline=1&rel=0&modestbranding=1"
                title="Live video{{ !empty($stream['channel']) ? ' on ' . $stream['channel'] : '' }}"
                allow="autoplay; encrypted-media; picture-in-picture; fullscreen" allowfullscreen
                referrerpolicy="strict-origin-when-cross-origin" loading="lazy"></iframe>
    </div>
    <div class="myt-row">
        <span class="myt-dot" aria-hidden="true"></span>
        <span class="myt-who">LIVE{{ !empty($stream['channel']) ? ' on ' . $stream['channel'] : '' }}</span>
        <a class="myt-out" href="{{ $stream['watchUrl'] ?? ('https://www.youtube.com/watch?v=' . $ytId) }}" target="_blank" rel="noopener">Watch on YouTube</a>
    </div>
</section>
@endif
