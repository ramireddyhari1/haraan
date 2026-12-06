<?php

declare(strict_types=1);

namespace App\Models;

use App\Models\Concerns\AuditsAdminChanges;
use Illuminate\Database\Eloquent\Builder;
use Illuminate\Database\Eloquent\Model;
use Illuminate\Database\Eloquent\Relations\BelongsTo;

/**
 * A team saved once — name, icon, players — and reused in Create Match by anyone who finds
 * it by name. See the saved_teams migration for the shape of `members`.
 *
 * @property int $id
 * @property string $name
 * @property string $name_key
 * @property string $sport
 * @property int $emblem
 * @property array<int, array<string, mixed>> $members
 * @property ?int $created_by
 * @property bool $is_hidden
 * @property int $times_used
 */
class SavedTeam extends Model
{
    use AuditsAdminChanges;

    protected $fillable = [
        'name', 'sport', 'emblem', 'members', 'created_by', 'is_hidden', 'times_used', 'last_used_at',
    ];

    protected $casts = [
        'members' => 'array',
        'emblem' => 'integer',
        'is_hidden' => 'boolean',
        'times_used' => 'integer',
        'last_used_at' => 'datetime',
    ];

    protected static function booted(): void
    {
        // The search key and the member index follow the name and the players on every save,
        // from the app or from /control alike.
        static::saving(function (SavedTeam $t): void {
            $t->name = trim(preg_replace('/\s+/u', ' ', (string) $t->name) ?? '');
            $t->name_key = self::keyFor($t->name);
            $ids = collect((array) $t->members)
                ->map(fn ($m) => trim((string) ($m['id'] ?? '')))
                ->filter()
                ->unique()
                ->values();
            $t->member_keys = $ids->isEmpty() ? null : '|' . $ids->implode('|') . '|';
        });
    }

    /** Lower case, single spaces: "  Kadapa  Kings " and "kadapa kings" are the same name. */
    public static function keyFor(string $name): string
    {
        return mb_strtolower(trim(preg_replace('/\s+/u', ' ', $name) ?? ''));
    }

    public function creator(): BelongsTo
    {
        return $this->belongsTo(User::class, 'created_by');
    }

    /** @param Builder<SavedTeam> $q */
    public function scopeVisible(Builder $q): Builder
    {
        return $q->where('is_hidden', false);
    }

    /** Teams this player made or plays in. @param Builder<SavedTeam> $q */
    public function scopeFor(Builder $q, User $user): Builder
    {
        $pid = (string) $user->player_id;

        return $q->where(function (Builder $w) use ($user, $pid): void {
            $w->where('created_by', $user->id);
            if ($pid !== '') {
                $w->orWhere('member_keys', 'like', '%|' . $pid . '|%');
            }
        });
    }

    public function playerCount(): int
    {
        return count((array) $this->members);
    }
}
