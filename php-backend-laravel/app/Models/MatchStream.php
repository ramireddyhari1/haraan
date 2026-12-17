<?php

declare(strict_types=1);

namespace App\Models;

use Illuminate\Database\Eloquent\Builder;
use Illuminate\Database\Eloquent\Model;
use Illuminate\Database\Eloquent\Relations\BelongsTo;

/**
 * One YouTube live broadcast of a match. The video is on YouTube, never here — this row is
 * which broadcast, on whose channel, and how it ended. See App\Services\YouTube\YouTubeLive.
 */
class MatchStream extends Model
{
    public const STATUS_CREATED = 'created';

    public const STATUS_LIVE = 'live';

    public const STATUS_ENDED = 'ended';

    public const STATUS_FAILED = 'failed';

    public const ENDED_REASONS = [
        'streamer' => 'Streamer ended it',
        'match_finished' => 'Match finished',
        'stale' => 'Streaming phone stopped responding',
        'restarted' => 'Streamer went live again',
        'switched_off' => 'YouTube Live switched off in /control',
        'admin' => 'Ended by Haraan',
        'youtube' => 'YouTube ended it',
    ];

    protected $fillable = [
        'match_id', 'user_id', 'source', 'broadcast_id', 'stream_id', 'video_id', 'privacy',
        'ingest_url', 'stream_key', 'status', 'started_at', 'last_heartbeat_at', 'ended_at',
        'ended_reason', 'last_error',
    ];

    protected $hidden = ['stream_key', 'ingest_url'];

    protected $casts = [
        'ingest_url' => 'encrypted',
        'stream_key' => 'encrypted',
        'started_at' => 'datetime',
        'last_heartbeat_at' => 'datetime',
        'ended_at' => 'datetime',
    ];

    public function match(): BelongsTo
    {
        return $this->belongsTo(LiveMatch::class, 'match_id');
    }

    public function user(): BelongsTo
    {
        return $this->belongsTo(User::class);
    }

    /** @param  Builder<self>  $query */
    public function scopeOpen(Builder $query): void
    {
        $query->whereNull('ended_at');
    }

    public function isEnded(): bool
    {
        return $this->ended_at !== null;
    }

    public function watchUrl(): ?string
    {
        return $this->video_id ? 'https://www.youtube.com/watch?v='.$this->video_id : null;
    }
}
