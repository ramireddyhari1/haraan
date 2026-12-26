{{-- The app's photo banners under the ActionBoard card (MainScreen.kt PulseSpotlight).
     A plain scroll-snap row: swiping is the browser's own, site.js adds the dots and the
     slow auto-advance, and without JS it is still a row you can swipe. --}}
@php $inviteText = "Let's play! I score our matches on Haraan. Live scores and stats for all of us. Join me: https://haraan.app"; @endphp
@if(count($spots))
<div class="pspot" data-pspot>
    <div class="pspot__track" data-pspot-track>
        @foreach($spots as $s)
            @switch($s['kind'])
                @case('ad')
                    <a class="pspot__card pspot__card--photo" @if($s['ad']->link_url) href="{{ route('site.ad.click', $s['ad']->id) }}" rel="sponsored noopener" @endif>
                        @if($s['ad']->image_url)<img src="{{ $s['ad']->image_url }}" alt="" loading="lazy" decoding="async">@endif
                        <span class="pspot__kicker">{{ $s['ad']->sponsor ?: 'Sponsored' }}</span>
                        <span class="pspot__foot"><span><b>{{ $s['ad']->title }}</b>@if($s['ad']->subtitle)<small>{{ $s['ad']->subtitle }}</small>@endif</span>@if($s['ad']->cta_text && $s['ad']->link_url)<em>{{ $s['ad']->cta_text }}</em>@endif</span>
                    </a>
                    @break
                @case('store')
                    <a class="pspot__card pspot__card--store" href="/store">
                        <span class="pspot__goods">@foreach($s['items'] as $g)<span><i><img src="{{ $g['image'] }}" alt="" loading="lazy" decoding="async"></i>{{ $g['label'] }}</span>@endforeach</span>
                        <span class="pspot__bar">Shop the Haraan Store<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.4" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d="M5 12h13M13 6l6 6-6 6"/></svg></span>
                    </a>
                    @break
                @case('match')
                    <a class="pspot__card pspot__card--photo" href="/gamehub/actionboard/create">
                        <img src="{{ $s['ground']['image'] }}" alt="" loading="lazy" decoding="async">
                        <span class="pspot__credit">{{ $s['ground']['name'] }}</span>
                        <span class="pspot__foot"><span><b>Got a game this week?</b><small>Start the match on Haraan. Friends join with the code.</small></span><em>Start a match</em></span>
                    </a>
                    @break
                @case('product')
                    <a class="pspot__card pspot__card--split" href="/store">
                        <span class="pspot__say pspot__say--navy"><small>{{ $s['sport'] }} · Haraan Store</small><b>{{ $s['title'] }}</b><em>See it in the Store</em></span>
                        <span class="pspot__pic pspot__pic--white"><img src="{{ $s['image'] }}" alt="" loading="lazy" decoding="async"></span>
                    </a>
                    @break
                @case('invite')
                    <a class="pspot__card pspot__card--split" href="https://wa.me/?text={{ rawurlencode($inviteText) }}" target="_blank" rel="noopener">
                        <span class="pspot__say"><b>Playing with friends?</b><small>Get them on Haraan: scores and stats for the whole team.</small>
                            <em class="is-wa"><svg viewBox="0 0 24 24" fill="currentColor" aria-hidden="true"><path d="M12 2a10 10 0 0 0-8.6 15.1L2 22l5-1.3A10 10 0 1 0 12 2zm0 18.2c-1.5 0-3-.4-4.3-1.2l-.3-.2-3 .8.8-2.9-.2-.3A8.2 8.2 0 1 1 12 20.2zm4.5-6.1c-.2-.1-1.5-.7-1.7-.8-.2-.1-.4-.1-.6.1l-.8 1c-.1.2-.3.2-.5.1a6.7 6.7 0 0 1-3.3-2.9c-.3-.4.2-.4.7-1.3.1-.2 0-.3 0-.4l-.8-1.8c-.2-.5-.4-.4-.6-.4h-.5c-.2 0-.4.1-.7.3-.2.3-.9.9-.9 2.1s.9 2.5 1 2.6c.1.2 1.8 2.7 4.3 3.8 1.6.7 2.2.7 3 .6.5-.1 1.5-.6 1.7-1.2.2-.6.2-1.1.2-1.2-.1-.1-.3-.2-.5-.3z"/></svg>Invite on WhatsApp</em></span>
                        @if($s['ground'])<span class="pspot__pic"><img src="{{ $s['ground']['image'] }}" alt="" loading="lazy" decoding="async"><span class="pspot__credit">{{ $s['ground']['name'] }}</span></span>@endif
                    </a>
                    @break
            @endswitch
        @endforeach
    </div>
    @if(count($spots) > 1)<div class="pspot__dots" data-pspot-dots aria-hidden="true">@foreach($spots as $s)<i class="{{ $loop->first ? 'is-on' : '' }}"></i>@endforeach</div>@endif
</div>
@endif
