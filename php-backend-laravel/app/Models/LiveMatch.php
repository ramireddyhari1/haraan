<?php

namespace App\Models;

use App\Models\Concerns\BroadcastsContentChanges;
use App\Models\User;
use Illuminate\Database\Eloquent\Builder;
use Illuminate\Database\Eloquent\Model;
use Illuminate\Database\Eloquent\Relations\BelongsTo;
use Illuminate\Support\Facades\DB;

class LiveMatch extends Model
{
    // Every save (incl. per-ball score updates) emits content.updated {domain: matches}
    // so the app's GameHub ActionBoard refreshes the live score in-place over Reverb.
    use BroadcastsContentChanges;

    protected string $contentDomain = 'matches';

    protected $guarded = [];

    /**
     * Delete cleanup. `player_match_stats` and `match_actions` cascade via FK, but
     * `match_xp_ledger` and `reputation_events` carry only a plain `match_id` index
     * — no FK, so they would be orphaned. The ledger especially MUST go: leaderboards
     * rank on it, so a deleted match's XP would keep counting (and a deleted cheated
     * match wouldn't undo the cheat). Runs for every delete path, admin or code.
     */
    protected static function booted(): void
    {
        // Whatever writes a finishing status — a result line, "Completed", the web console —
        // the match is stamped finished. Clearing it is deliberate only (MatchCompletion::reopen).
        static::saving(function (self $match): void {
            if ($match->completed_at === null && self::statusMeansFinished($match->status)) {
                $match->completed_at = now();
            }
        });

        static::deleting(function (self $match): void {
            DB::transaction(function () use ($match): void {
                DB::table('match_xp_ledger')->where('match_id', $match->id)->delete();
                DB::table('reputation_events')->where('match_id', $match->id)->delete();
            });
        });
    }

    /** Reach tiers. STATE is reserved for a later phase (column already exists). */
    public const VIS_LOCAL = 'LOCAL';
    public const VIS_FEATURED = 'FEATURED';

    protected $casts = [
        // Written match analysis timestamp — without this it arrives as a raw string
        // and every ->toIso8601String() on it is a 500.
        'insights_at' => 'datetime',
        'probability' => 'array',
        'projected_score' => 'array',
        'batters' => 'array',
        'bowler' => 'array',
        'over_summary' => 'array',
        'timeline' => 'array',
        // Per-sport score shape — badminton games/serve, football half/clock.
        // See the create_match_events migration.
        'sport_state' => 'array',
        'home_squad' => 'array',
        'away_squad' => 'array',

        // ActionBoard ranking / verification
        'base_xp' => 'integer',
        'home_captain_confirmed' => 'boolean',
        'away_captain_confirmed' => 'boolean',
        'is_ranked' => 'boolean',
        'is_private' => 'boolean',
        'verification_deadline' => 'datetime',
        'verified_at' => 'datetime',
        'featured_at' => 'datetime',
        // Future kick-off time when the creator scheduled the match; NULL = play now.
        'scheduled_at' => 'datetime',
        // When the match finished, by whichever path ended it. The single "is it over" fact.
        'completed_at' => 'datetime',
        'hidden_at' => 'datetime',
        // "Looking for players" — open-to-join discovery + how many more are wanted.
        'open_to_join' => 'boolean',
        'slots_needed' => 'integer',
    ];

    /** Owning organization unit (district/venue). Nullable; scoping not yet enabled. */
    public function organization(): BelongsTo
    {
        return $this->belongsTo(OrganizationUnit::class, 'organization_id');
    }

    public function hiddenBy(): BelongsTo
    {
        return $this->belongsTo(User::class, 'hidden_by');
    }

    public function joinRequests(): \Illuminate\Database\Eloquent\Relations\HasMany
    {
        return $this->hasMany(MatchJoinRequest::class, 'match_id');
    }

    public function xpRows(): \Illuminate\Database\Eloquent\Relations\HasMany
    {
        return $this->hasMany(MatchXpLedger::class, 'match_id');
    }

    /** Left unfinished and closed (by its creator, the stale sweep, or Haraan). */
    public function isAbandoned(): bool
    {
        return $this->completed_at === null && strtolower(trim((string) $this->status)) === 'abandoned';
    }

    /** The user who created/hosted this match. */
    public function user(): BelongsTo
    {
        return $this->belongsTo(User::class, 'user_id');
    }

    /**
     * The single source of truth for "who may see which match".
     *
     * Every PUBLIC match is visible to everyone, signed in or not (product
     * decision 2026-07-21): a guest browsing the ActionBoard sees the whole
     * public feed, not a teaser. Privacy is carried solely by `is_private`.
     *
     *   everyone (incl. guests) → every non-private match
     *   private                 → nobody here; creator / squad / join code only
     *
     * FEATURED no longer gates *visibility* — it is now purely a curation
     * signal driving ordering and which group a match renders in. `$scope`
     * still narrows intent for callers that want one slice.
     *
     * @param  string|null  $scope  'local' | 'featured' | 'all' | null (default: all public)
     */
    public function scopeVisibleTo(Builder $query, ?User $viewer, ?string $scope = null): Builder
    {
        // Private matches never surface in any feed — they are reachable only by
        // join code or direct detail lookup (see isVisibleTo / scopeByJoinCode).
        // Hidden by Haraan (/control → Matches → Hide) leaves every public list too.
        $query->where('is_private', false)->whereNull('hidden_at');

        if ($scope === 'featured') {
            return $query->where('visibility', self::VIS_FEATURED);
        }

        if ($scope === 'local') {
            // An explicit district slice still needs an identity to resolve
            // "local to whom"; a guest has no district, so it yields nothing.
            if ($viewer === null) {
                return $query->whereRaw('1 = 0');
            }
            return $query->where('visibility', self::VIS_LOCAL)
                ->where('district', $viewer->district);
        }

        // Default: the entire public feed, for every viewer.
        return $query;
    }

    /** Find a match by its share/join code (private-match access path). */
    public function scopeByJoinCode(Builder $query, string $code): Builder
    {
        return $query->where('join_code', strtoupper(trim($code)));
    }

    /**
     * Matches that are over. Use this, never `lower(status) = 'completed'`: cricket ends a
     * chase by writing its result into `status`, so a status test misses every cricket match
     * that finished on the field.
     */
    public function scopeFinished(Builder $query): Builder
    {
        return $query->whereNotNull('completed_at');
    }

    public function isFinished(): bool
    {
        return $this->completed_at !== null;
    }

    /**
     * Over for scoring: finished (stamped or by its result line) or abandoned. A cricket
     * match keeps its RESULT in `status` ("RB won by 1 wicket"), never "completed", so a
     * bare `status === 'completed'` check let a finished match be scored again — and the
     * first ball re-sent "start", wiping the innings and counting from zero.
     */
    public function scoringLocked(): bool
    {
        return $this->isFinished()
            || self::statusMeansFinished($this->status)
            || strtolower(trim((string) $this->status)) === 'abandoned';
    }

    /**
     * Does a status string describe a finished match — "Completed", or a result line such as
     * "KDW won by 3 wickets" / "Match tied"?
     */
    public static function statusMeansFinished(?string $status): bool
    {
        $s = strtolower(trim((string) $status));

        return in_array($s, ['completed', 'finished', 'match tied', 'no result'], true)
            || str_contains($s, ' won by ')
            // A cricket match its scorer ended early with a winner.
            || str_contains($s, ' won · ended early');
    }

    /**
     * Which side a registered player is on in this match — 'home', 'away', or null.
     */
    public function sideOf(?User $player): ?string
    {
        $pid = trim((string) ($player?->player_id ?? ''));
        if ($pid === '') {
            return null;
        }
        foreach (['home' => $this->home_squad, 'away' => $this->away_squad] as $side => $squad) {
            foreach ((array) $squad as $p) {
                if (is_array($p) && (string) ($p['id'] ?? '') === $pid) {
                    return $side;
                }
            }
        }

        return null;
    }

    /**
     * Which side this user's post-match rewards count for. Wider than {@see sideOf}: the
     * match's creator is always in, even when the squads don't link their account — creating
     * a match never put them in one, so a creator who typed their own name (a guest entry)
     * or left themselves out got no rewards screen at all.
     *
     * 'home' / 'away' when the side is known (a linked entry, or — for the creator only — an
     * unlinked entry carrying their exact name); '' for a creator in neither squad (they
     * count, the result is just not theirs); null when this user has no part in the match.
     */
    public function rewardSideOf(?User $user): ?string
    {
        if ($user === null) {
            return null;
        }
        $side = $this->sideOf($user);
        if ($side !== null) {
            return $side;
        }
        if ($user->is_guest || (int) $this->user_id !== (int) $user->id) {
            return null;
        }

        $name = mb_strtolower(trim((string) $user->name));
        if ($name !== '') {
            foreach (['home' => $this->home_squad, 'away' => $this->away_squad] as $s => $squad) {
                foreach ((array) $squad as $p) {
                    if (is_array($p) && trim((string) ($p['id'] ?? '')) === ''
                        && mb_strtolower(trim((string) ($p['name'] ?? ''))) === $name) {
                        return $s;
                    }
                }
            }
        }

        return '';
    }

    /**
     * Squad entries flagged captain (or vice-captain) for a side. Empty when the creator
     * didn't mark anyone.
     *
     * @return array<int, array<string, mixed>>
     */
    public function leadersOf(string $side, bool $includeVice = true): array
    {
        $squad = (array) ($side === 'home' ? $this->home_squad : $this->away_squad);

        return array_values(array_filter($squad, static fn ($p): bool => is_array($p)
            && (! empty($p['isCaptain']) || ($includeVice && ! empty($p['isViceCaptain'])))));
    }

    /** Is this viewer one of the registered players in either squad? */
    public function hasSquadMember(?User $viewer): bool
    {
        if ($viewer === null || empty($viewer->player_id)) {
            return false;
        }
        $pid = (string) $viewer->player_id;
        foreach (array_merge($this->home_squad ?? [], $this->away_squad ?? []) as $p) {
            if (is_array($p) && (string) ($p['id'] ?? '') === $pid) {
                return true;
            }
        }
        return false;
    }

    /** True when this viewer is allowed to see this single match (for detail/show). */
    public function isVisibleTo(?User $viewer): bool
    {
        if ($viewer?->isSuperAdmin()) {
            return true;
        }
        // Private matches: only the creator or an added squad member may reach them
        // by id. Everyone else must use the join code (handled outside this check).
        // A match Haraan hid is the same: only the people in it still see it.
        if ($this->is_private || $this->hidden_at !== null) {
            return $viewer !== null
                && ((int) $this->user_id === (int) $viewer->id || $this->hasSquadMember($viewer));
        }
        // Any public match (LOCAL or FEATURED) is open to everyone, guests
        // included. Mirrors scopeVisibleTo: if it can appear in the feed it must
        // be reachable by id, or tapping a card 404s.
        return true;
    }

    /**
     * Count distinct registered players (squad entries with a non-null id)
     * on a given side. Guests (id === null) do not count toward Ranked.
     */
    public function distinctRegisteredPlayers(string $side): int
    {
        $squad = ($side === 'home' ? $this->home_squad : $this->away_squad) ?? [];
        $ids = [];
        foreach ($squad as $p) {
            $id = is_array($p) ? ($p['id'] ?? null) : null;
            if (!empty($id)) {
                $ids[$id] = true;
            }
        }
        return count($ids);
    }
}
