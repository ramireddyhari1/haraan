{{-- The panels the app draws from /control → App Content: a tile panel ("Run it on Haraan")
     and a rail of cards ("More from Haraan"). Same rows, same words, same drawings. --}}
@php
    $playLink = \App\Support\PlatformRules::string('app.update_url');
    $inviteText = "Let's play! I score our matches on Haraan. Live scores and stats for all of us. Join me: https://haraan.app";
    // Where each tile goes on the website. Tournaments are run in the app only.
    $tileUrl = fn (array $t): string => match ($t['action']) {
        'create_match' => '/gamehub/actionboard/create',
        'create_tournament' => $playLink,
        'invite' => 'https://wa.me/?text='.rawurlencode($inviteText),
        'support' => '/support',
        'store' => '/store',
        'events' => '/events',
        'membership' => '/membership',
        default => preg_match('~^(https://|/)~', $t['url']) ? $t['url'] : '/gamehub',
    };
    $tileArt = fn (array $t): string => match ($t['action']) {
        'create_tournament', 'membership' => 'trophy',
        'create_match' => 'scoreboard',
        'support' => 'chat',
        'invite' => 'squad',
        'store' => 'gear',
        'events' => 'stadium',
        default => preg_match('/venue|turf|ground|court/i', $t['title']) ? 'stadium' : 'court',
    };
    $away = fn (string $u): bool => str_starts_with($u, 'https://') && ! str_starts_with($u, url('/')) && ! preg_match('~^https://(www\.)?haraan\.(app|com)(/|$)~', $u);
@endphp
@foreach($blocks as $block)
    @if($block['type'] === 'tile_group')
        @php $panel = preg_match('/^#[0-9a-f]{6}$/i', (string) ($block['config']['color'] ?? '')) ? $block['config']['color'] : '#0F8A4E'; @endphp
        <div class="ptiles" style="background: {{ $panel }}">
            <div class="ptiles__hero">
                @if(!empty($block['config']['hero_image']))<img src="{{ $block['config']['hero_image'] }}" alt="" loading="lazy" decoding="async">@else @include('site.partials.pulse-art', ['kind' => 'court']) @endif
                <strong>{{ $block['config']['hero_text'] ?? $block['title'] }}</strong>
            </div>
            @foreach($block['config']['items'] as $t)
                @php $to = $tileUrl($t); @endphp
                <a class="ptiles__cell" href="{{ $to }}" @if($away($to)) target="_blank" rel="noopener" @endif>
                    <strong>{{ $t['title'] }}</strong>
                    @if($t['subtitle'] !== '')<span>{{ $t['subtitle'] }}</span>@endif
                    @include('site.partials.pulse-art', ['kind' => $tileArt($t)])
                </a>
            @endforeach
        </div>
    @else
        <div class="mhub__head"><div><h3>{{ $block['title'] ?: 'More from Haraan' }}</h3></div></div>
        <div class="pcards">
            @foreach($block['config']['items'] as $t)
                @php $to = $tileUrl($t); @endphp
                <a class="pcards__card" href="{{ $to }}" @if($away($to)) target="_blank" rel="noopener" @endif>
                    <strong>{{ $t['title'] }}</strong>
                    <span class="pcards__pic">@if($t['image'] !== '')<img src="{{ $t['image'] }}" alt="" loading="lazy" decoding="async">@else @include('site.partials.pulse-art', ['kind' => $tileArt($t)]) @endif</span>
                    <em>{{ $t['cta'] !== '' ? $t['cta'] : 'Open' }}</em>
                </a>
            @endforeach
        </div>
    @endif
@endforeach
