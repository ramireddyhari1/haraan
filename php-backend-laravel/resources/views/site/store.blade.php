@extends('site.layout')
@section('body_class', 'store-page')
@section('content')
{{-- The app's Store tab (StoreTabScreen.kt): category circles, product cards, and Amazon's
     own statement. Prices show only while Amazon's figure is fresh. --}}
<div class="pstore">
    <h1>{{ $q !== '' ? 'Results for “'.$q.'”' : 'Gear for your next game' }}</h1>

    @if($categories->count() > 1)
    <nav class="pstore__cats" aria-label="Categories">
        @foreach($categories as $key => $c)
            <a class="pstore__cat {{ $key === $category ? 'is-on' : '' }}" href="{{ $key === $category ? '/store' : '/store?category='.$key }}" @if($key === $category) aria-current="true" @endif>
                <i><img src="{{ $c['image'] }}" alt="" loading="lazy" decoding="async"></i>{{ $c['label'] }}
            </a>
        @endforeach
    </nav>
    @endif

    @if($products->isEmpty())
        <p class="pstore__none">{{ $categories->isEmpty() ? 'The Store is being stocked. Check back soon.' : 'Nothing here matches that.' }} @if($categories->isNotEmpty())<a href="/store">See everything</a>@endif</p>
    @else
        <div class="pstore__grid">
            @foreach($products as $p)
                @php $amazon = str_contains((string) parse_url($p['buyUrl'], PHP_URL_HOST), 'amazon.'); @endphp
                <a class="pstore__item" href="{{ $p['buyUrl'] }}" target="_blank" rel="sponsored noopener">
                    <img src="{{ $p['image'] }}" alt="" loading="lazy" decoding="async">
                    <small>{{ $p['brand'] ?: (\App\Models\StoreProduct::SPORTS[$p['sport']] ?? '') }}</small>
                    <strong>{{ $p['title'] }}</strong>
                    <span class="pstore__price">
                        @if($p['price'] !== null)<b>₹{{ number_format($p['price']) }}</b>@if($p['mrp'] && $p['mrp'] > $p['price'])<s>₹{{ number_format($p['mrp']) }}</s>@endif
                        @elseif($amazon)See price on Amazon
                        @endif
                    </span>
                    <em>{{ $amazon ? 'Buy on Amazon' : 'Buy' }}</em>
                </a>
            @endforeach
        </div>
        <p class="pstore__note">As an Amazon Associate, Haraan earns from qualifying purchases.@if($products->contains(fn ($p) => $p['price'] !== null)) Prices are Amazon’s and can change; the price on Amazon when you buy is the one that applies.@endif</p>
    @endif
</div>
@endsection
