<?php

declare(strict_types=1);

namespace App\Models;

use Illuminate\Database\Eloquent\Model;
use Illuminate\Database\Eloquent\Relations\BelongsTo;

/**
 * One XP correction made by hand in /control, with the reason. Added to the player's
 * ranked or casual total by {@see \App\Services\PlayerXpLedgerService::reaggregatePlayerXp()},
 * so it survives every later match settlement. All-time totals only: the monthly boards
 * read match_xp_ledger and are not changed by it.
 */
class XpAdjustment extends Model
{
    public const POOLS = [
        'ranked' => 'Ranked XP',
        'casual' => 'Casual XP',
    ];

    protected $guarded = [];

    protected $casts = [
        'amount' => 'integer',
    ];

    public function user(): BelongsTo
    {
        return $this->belongsTo(User::class);
    }

    public function creator(): BelongsTo
    {
        return $this->belongsTo(User::class, 'created_by');
    }

    public static function totalFor(string $playerId, string $pool): int
    {
        return (int) self::query()->where('player_id', $playerId)->where('pool', $pool)->sum('amount');
    }
}
