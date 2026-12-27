<x-filament-panels::page>
    <style>
        .pa-tabs{display:flex;gap:22px;border-bottom:1px solid #e2e8f0}
        .pa-tabs button{padding:0 0 10px;font-size:14px;font-weight:600;color:#64748b;border-bottom:2px solid transparent;margin-bottom:-1px}
        .pa-tabs button[aria-pressed=true]{color:#0f172a;border-bottom-color:#2563eb}
        .pa-note{font-size:13.5px;line-height:1.55;color:#475569;max-width:74ch}
        .pa-note a,.pa-link{color:#2563eb;font-weight:600}
        .pa-note a:hover,.pa-link:hover{text-decoration:underline;text-underline-offset:3px}
        .pa-list{border-top:1px solid #e2e8f0}
        .pa-row{display:grid;grid-template-columns:176px minmax(0,1fr);gap:22px;padding:20px 0;border-bottom:1px solid #e2e8f0}
        .pa-photo{display:block;width:176px;height:176px;border-radius:10px;overflow:hidden;background:#e2e8f0}
        .pa-photo img{width:100%;height:100%;object-fit:cover}
        .pa-name{font-size:16px;font-weight:650;color:#0f172a}
        .pa-meta{font-size:13px;color:#64748b;margin-top:2px}
        .pa-prompt{margin:12px 0 14px;font-size:12.5px;line-height:1.5;color:#475569;max-width:90ch}
        .pa-prompt summary{cursor:pointer;color:#475569;font-weight:600}
        .pa-prompt p{margin-top:8px;padding-left:12px;border-left:2px solid #cbd5e1;white-space:pre-wrap;user-select:all}
        .pa-acts{display:flex;flex-wrap:wrap;gap:8px;align-items:center}
        .pa-done{display:grid;grid-template-columns:56px minmax(0,1fr) auto;gap:14px;align-items:center;padding:12px 0;border-bottom:1px solid #e2e8f0}
        .pa-thumb{width:56px;height:56px;border-radius:8px;background:#0D2B4A;overflow:hidden}
        .pa-thumb img{width:100%;height:100%;object-fit:cover}
        .pa-thumb.pa-none{background:#e2e8f0}
        .pa-empty{padding:36px 0;font-size:14px;color:#64748b}
        .dark .pa-tabs,.dark .pa-list,.dark .pa-row,.dark .pa-done{border-color:rgba(255,255,255,.1)}
        .dark .pa-tabs button[aria-pressed=true],.dark .pa-name{color:#f1f5f9}
        .dark .pa-note,.dark .pa-prompt,.dark .pa-prompt summary,.dark .pa-meta,.dark .pa-empty,.dark .pa-tabs button{color:#94a3b8}
        .dark .pa-note a,.dark .pa-link{color:#60a5fa}
        .dark .pa-photo,.dark .pa-thumb.pa-none{background:rgba(255,255,255,.08)}
        .dark .pa-prompt p{border-color:rgba(255,255,255,.2)}
        @media (max-width:640px){
            .pa-row{grid-template-columns:96px minmax(0,1fr);gap:14px}
            .pa-photo{width:96px;height:96px}
            .pa-acts{grid-column:1/-1}
            .pa-done{grid-template-columns:56px minmax(0,1fr)}
        }
    </style>

    <div class="pa-tabs">
        <button type="button" wire:click="setTab('waiting')" aria-pressed="{{ $tab === 'waiting' ? 'true' : 'false' }}">Waiting ({{ number_format($waitingCount) }})</button>
        <button type="button" wire:click="setTab('finished')" aria-pressed="{{ $tab === 'finished' ? 'true' : 'false' }}">Finished</button>
    </div>

    @if ($tab === 'waiting')
        <p class="pa-note">
            @if ($byHand)
                Download the photo and copy the prompt, make the picture in your image tool, then upload it here. The player is notified when you save.
            @else
                New photos go to Haraan AI right now, so nothing new will arrive here. Change “Who makes the avatar” in Platform rules to make them by hand.
            @endif
            @if ($withLogo)
                Attach the <a href="{{ asset('images/haraan-mark.png') }}" download="haraan-h-logo.png">Haraan H logo</a> as the second picture; the prompt refers to it.
            @endif
        </p>

        <div class="pa-list" wire:poll.60s>
            @forelse ($rows as $row)
                @php
                    $user = $row->user;
                    $photo = route('control.avatar-request.photo', ['id' => $row->id, 'v' => substr(md5((string) $row->face_photo), 0, 8)]);
                    $about = collect([$user?->player_id, $user?->primary_sport ?: null, $user?->district ?: null])->filter()->implode(' · ');
                @endphp
                <article class="pa-row" wire:key="avatar-{{ $row->id }}">
                    <a class="pa-photo" href="{{ $photo }}" target="_blank" rel="noopener" title="Open full size"><img src="{{ $photo }}" alt="Face photo of {{ $user?->name }}" loading="lazy"></a>
                    <div>
                        <div class="pa-name">{{ $user?->name ?: 'Unnamed player' }}</div>
                        <div class="pa-meta">{{ $about }}</div>
                        <div class="pa-meta">Sent {{ $row->created_at->diffForHumans() }}@if (filled($user?->player_avatar)), replaces their current avatar @endif</div>
                        <details class="pa-prompt" wire:ignore>
                            <summary>Read the prompt</summary>
                            <p>{{ $prompts[$row->id] ?? '' }}</p>
                        </details>
                        <div class="pa-acts">
                            <x-filament::button tag="a" color="gray" icon="heroicon-m-arrow-down-tray" href="{{ $photo }}&amp;download=1">Download photo</x-filament::button>
                            <x-filament::button
                                color="gray" icon="heroicon-m-clipboard-document"
                                data-prompt="{{ $prompts[$row->id] ?? '' }}"
                                x-data="{ copied: false }"
                                x-on:click="navigator.clipboard.writeText($el.dataset.prompt).then(() => { copied = true; setTimeout(() => copied = false, 2000) })"
                            ><span x-text="copied ? 'Copied' : 'Copy prompt'">Copy prompt</span></x-filament::button>
                            {{ ($this->uploadAvatarAction)(['request' => $row->id]) }}
                            {{ ($this->askAgainAction)(['request' => $row->id]) }}
                            <x-filament-actions::group
                                :actions="[
                                    ($this->swapPhotoAction)(['request' => $row->id]),
                                    ($this->useProfilePhotoAction)(['request' => $row->id]),
                                    ($this->removeAction)(['request' => $row->id]),
                                ]"
                                label="More" icon="heroicon-m-ellipsis-horizontal" color="gray" :button="true"
                            />
                        </div>
                    </div>
                </article>
            @empty
                <p class="pa-empty">No photos waiting. New ones show here as players send them.</p>
            @endforelse
        </div>
    @else
        <div class="pa-list">
            @forelse ($rows as $row)
                @php
                    $user = $row->user;
                    $done = $row->status === \App\Models\AvatarRequest::DONE;
                    $by = $row->handler?->name ? ' by ' . $row->handler->name : '';
                    $when = $row->handled_at?->timezone('Asia/Kolkata')->format('j M, g:i A');
                @endphp
                <div class="pa-done" wire:key="finished-{{ $row->id }}">
                    <div @class(['pa-thumb', 'pa-none' => ! $done || blank($user?->player_avatar)])>
                        @if ($done && filled($user?->player_avatar))
                            <img src="{{ \App\Support\MediaUrl::resolve($user->player_avatar) }}" alt="" loading="lazy">
                        @endif
                    </div>
                    <div>
                        <div class="pa-name">{{ $user?->name ?: 'Unnamed player' }}</div>
                        <div class="pa-meta">{{ ['done' => 'Avatar sent', 'rejected' => 'Asked for another photo', 'removed' => 'Photo removed, player not told'][$row->status] ?? '' }}{{ $by }}, {{ $when }}</div>
                        @if (filled($row->problem))<div class="pa-meta">{{ $row->problem }}</div>@endif
                    </div>
                    @if ($user)
                        <div class="pa-acts">
                        @if ($row->unanswered())
                            @if ($row->reminded_at?->isAfter(now()->subDay()))
                                <span class="pa-meta">Reminded {{ $row->reminded_at->diffForHumans() }}</span>
                            @else
                                <x-filament::button size="sm" color="gray" wire:click="remind({{ $row->id }})">Remind them</x-filament::button>
                            @endif
                        @endif
                        <a class="pa-link" href="{{ \App\Filament\Resources\AppUsers\AppUserResource::getUrl('view', ['record' => $user]) }}">Open player</a>
                        </div>
                    @endif
                </div>
            @empty
                <p class="pa-empty">Nothing finished yet.</p>
            @endforelse
        </div>
    @endif

    @if ($remaining > 0)
        <div><x-filament::button color="gray" wire:click="more">Show more ({{ number_format($remaining) }} left)</x-filament::button></div>
    @endif
</x-filament-panels::page>
