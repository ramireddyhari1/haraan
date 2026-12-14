<?php

declare(strict_types=1);

namespace App\Models;

use App\Models\Concerns\BroadcastsContentChanges;
use App\Models\Concerns\TargetsOrganizations;
use Illuminate\Database\Eloquent\Builder;
use Illuminate\Database\Eloquent\Model;

/**
 * One ordered, typed block of the app home screen. Visibility layers (see
 * isVisibleFor): is_active + schedule window → org/district targeting →
 * feature-flag gate. The app renders blocks in sort_order by `type`.
 */
final class HomeBlock extends Model
{
    use BroadcastsContentChanges;
    use TargetsOrganizations;

    /** Clients refetch /api/home/layout when blocks change. */
    protected string $contentDomain = 'home';

    /** Block types the app knows how to render. Adding one is data-only here. */
    public const TYPES = [
        'hero' => 'Hero / ActionBoard banner',
        'sports_chips' => 'Sports chips row',
        'ad_strip' => 'Ad / promo strip',
        'feed_section' => 'Feed section (For You / Trending)',
        'venues' => 'Popular venues carousel',
        'leaderboard' => 'Leaderboard teaser',
        'actionboard' => 'ActionBoard summary',
        'tile_group' => 'Tile panel (photo + three tiles on a colour panel)',
        'promo_cards' => 'Promo cards rail (swipeable cards with a button)',
    ];

    /** Types edited as heading + tiles in /control instead of raw params. */
    public const TILE_TYPES = ['tile_group', 'promo_cards'];

    /** Where a tile can send the player. The app maps each key to a screen. */
    public const TILE_ACTIONS = [
        'create_match' => 'Start a match (create wizard)',
        'create_tournament' => 'Host a tournament (tournament wizard)',
        'invite' => 'Invite friends (WhatsApp share)',
        'support' => 'Support chat',
        'store' => 'Store tab',
        'events' => 'Events tab',
        'membership' => 'Membership plans',
        'url' => 'Open a link',
    ];

    protected $fillable = [
        'type', 'title', 'config', 'sort_order', 'is_active',
        'organization_ids', 'feature_flag_key', 'starts_at', 'ends_at',
    ];

    protected $casts = [
        'config' => 'array',
        'organization_ids' => 'array',
        'is_active' => 'boolean',
        'starts_at' => 'datetime',
        'ends_at' => 'datetime',
    ];

    /** Active + currently within any configured schedule window. */
    public function scopeLive(Builder $query): Builder
    {
        return $query
            ->where('is_active', true)
            ->where(fn ($q) => $q->whereNull('starts_at')->orWhere('starts_at', '<=', now()))
            ->where(fn ($q) => $q->whereNull('ends_at')->orWhere('ends_at', '>=', now()));
    }

    /** Whether this (already schedule-live) block should show for a given viewer. */
    public function isVisibleFor(?User $user, ?string $appVersion = null): bool
    {
        if (! $this->matchesOrganization($user)) {
            return false;
        }

        if ($this->feature_flag_key !== null) {
            $flag = FeatureFlag::where('key', $this->feature_flag_key)->first();
            if ($flag === null || ! $flag->isEnabledFor($user, $appVersion)) {
                return false;
            }
        }

        return true;
    }

    /** Shape sent to the app. */
    public function toAppArray(): array
    {
        return [
            'id' => $this->id,
            'type' => $this->type,
            'title' => $this->title,
            'config' => (object) $this->appConfig(),
        ];
    }

    /**
     * Config as the app reads it. Tile items carry an absolute image URL (an upload in
     * /control is a storage path), and only the fields the app knows.
     */
    private function appConfig(): array
    {
        $config = $this->config ?? [];
        if (in_array($this->type, self::TILE_TYPES, true)) {
            $config['items'] = collect($config['items'] ?? [])
                ->filter(fn ($item): bool => is_array($item) && trim((string) ($item['title'] ?? '')) !== '')
                ->map(fn (array $item): array => [
                    'title' => (string) ($item['title'] ?? ''),
                    'subtitle' => (string) ($item['subtitle'] ?? ''),
                    'cta' => (string) ($item['cta'] ?? ''),
                    'image' => \App\Support\MediaUrl::resolve($item['image'] ?? null) ?? '',
                    'action' => (string) ($item['action'] ?? ''),
                    'url' => (string) ($item['url'] ?? ''),
                ])
                ->values()
                ->all();
            if (! empty($config['hero_image'])) {
                $config['hero_image'] = \App\Support\MediaUrl::resolve($config['hero_image']) ?? '';
            }
        }

        return $config;
    }
}
