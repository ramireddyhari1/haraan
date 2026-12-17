<?php

declare(strict_types=1);

namespace App\Models;

use Illuminate\Database\Eloquent\Model;
use Illuminate\Database\Eloquent\Relations\BelongsTo;

/**
 * A player's YouTube channel, connected so Haraan can create live broadcasts on it.
 * See App\Services\YouTube\YouTubeLive.
 */
class YouTubeConnection extends Model
{
    protected $table = 'youtube_connections';

    protected $fillable = [
        'user_id', 'channel_id', 'channel_title', 'channel_thumbnail', 'refresh_token',
        'live_enabled', 'live_checked_at', 'connected_at', 'revoked_at',
    ];

    /** Never serialised: the refresh token is a standing grant on someone's channel. */
    protected $hidden = ['refresh_token'];

    protected $casts = [
        'refresh_token' => 'encrypted',
        'live_enabled' => 'boolean',
        'live_checked_at' => 'datetime',
        'connected_at' => 'datetime',
        'revoked_at' => 'datetime',
    ];

    public function user(): BelongsTo
    {
        return $this->belongsTo(User::class);
    }

    public function isRevoked(): bool
    {
        return $this->revoked_at !== null;
    }
}
