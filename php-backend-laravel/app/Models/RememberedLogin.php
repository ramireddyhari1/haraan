<?php

declare(strict_types=1);

namespace App\Models;

use Illuminate\Database\Eloquent\Model;
use Illuminate\Database\Eloquent\Relations\BelongsTo;

/**
 * A phone's one-tap sign-in key for one account. Only the hash is stored.
 *
 * @property int $id
 * @property int $user_id
 * @property string $token_hash
 * @property string $install_id
 * @property int $token_version
 * @property \Illuminate\Support\Carbon $expires_at
 * @property \Illuminate\Support\Carbon|null $last_used_at
 */
class RememberedLogin extends Model
{
    protected $fillable = ['user_id', 'token_hash', 'install_id', 'token_version', 'expires_at', 'last_used_at'];

    protected $casts = [
        'expires_at' => 'datetime',
        'last_used_at' => 'datetime',
        'token_version' => 'integer',
    ];

    public function user(): BelongsTo
    {
        return $this->belongsTo(User::class);
    }

    public static function hash(string $plain): string
    {
        return hash('sha256', $plain);
    }
}
