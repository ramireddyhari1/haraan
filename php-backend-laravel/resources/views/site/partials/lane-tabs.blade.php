{{-- The app's lane strip (MainScreen.kt LaneTabs): Events, Pulse, Store, an icon over each
     word. The open lane is a sheet cut from the page colour, so it runs straight into the
     content under it. Rendered on the server; site.js only slides the sheet on tap.

     @param string $lane  events | pulse | store | '' (none of them) --}}
@php
    $laneTabs = [
        ['events', '/events', 'Events', '<path d="M3 8.5V6.8A1.8 1.8 0 0 1 4.8 5h14.4A1.8 1.8 0 0 1 21 6.8v1.7a3.5 3.5 0 0 0 0 7v1.7a1.8 1.8 0 0 1-1.8 1.8H4.8A1.8 1.8 0 0 1 3 17.2v-1.7a3.5 3.5 0 0 0 0-7z"/><path d="M13 8.2v1.4M13 11.3v1.4M13 14.4v1.4"/>'],
        ['pulse', '/gamehub', 'Pulse', '<path d="M4 3v3l3-1.5zM12 2v3l3-1.5zM18.5 3v3l3-1.5z"/><ellipse cx="12" cy="10" rx="9" ry="2.6"/><path d="M3 10v8.4c0 .9 2.2 1.9 6 2.3v-4.2h6v4.2c3.8-.4 6-1.4 6-2.3V10"/>'],
        ['store', '/store', 'Store', '<path d="M4.5 4h15l1.5 5.5a2.8 2.8 0 0 1-3 2.5 3 3 0 0 1-3-2.2 3 3 0 0 1-6 0A3 3 0 0 1 6 12a2.8 2.8 0 0 1-3-2.5z"/><path d="M5 12v7.2c0 .5.4.8.8.8h12.4c.5 0 .8-.4.8-.8V12M9 4v5.8M15 4v5.8"/>'],
    ];
    $laneAt = array_search($lane, array_column($laneTabs, 0), true);
@endphp
<nav class="lanes" aria-label="Haraan" @if($laneAt !== false) style="--lane: {{ $laneAt }}" @endif>
    @if($laneAt !== false)<span class="lanes__sheet" aria-hidden="true"></span>@endif
    @foreach($laneTabs as $i => [$key, $href, $label, $icon])
        <a class="lanes__tab {{ $i === $laneAt ? 'is-on' : '' }}" href="{{ $href }}" @if($i === $laneAt) aria-current="page" @endif>
            <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.7" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">{!! $icon !!}</svg>
            <span>{{ $label }}</span>
        </a>
    @endforeach
</nav>
