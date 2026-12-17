<?php

declare(strict_types=1);

namespace App\Models;

use App\Models\Concerns\AuditsAdminChanges;
use App\Support\MediaUrl;
use Illuminate\Database\Eloquent\Model;
use Illuminate\Database\Eloquent\Relations\BelongsTo;

/**
 * One side entered in a tournament: name, crest, squad.
 *
 * `members` matches `saved_teams.members` exactly (id, name, isCaptain, isViceCaptain,
 * isBench), so a squad built once in Create Match loads here without translation.
 *
 * @property int $id
 * @property int $tournament_id
 * @property string $name
 * @property string $name_key
 * @property ?string $logo_path
 * @property ?string $emblem
 * @property array<int, array<string, mixed>> $members
 * @property int $sort
 * @property ?int $created_by
 */
class TournamentTeam extends Model
{
    use AuditsAdminChanges;

    protected $fillable = ['tournament_id', 'name', 'logo_path', 'emblem', 'members', 'sort', 'created_by'];

    protected $casts = [
        'members' => 'array',
        'sort' => 'integer',
    ];

    protected static function booted(): void
    {
        // The search key follows the name on every save, from the app or /control alike.
        static::saving(function (TournamentTeam $t): void {
            $t->name = trim(preg_replace('/\s+/u', ' ', (string) $t->name) ?? '');
            $t->name_key = SavedTeam::keyFor($t->name);
        });
    }

    public function tournament(): BelongsTo
    {
        return $this->belongsTo(Tournament::class);
    }

    public function creator(): BelongsTo
    {
        return $this->belongsTo(User::class, 'created_by');
    }

    /** The squad split the host arranged: who starts, who waits. */
    public function playingEleven(): array
    {
        return array_values(array_filter((array) $this->members, fn ($m) => empty($m['isBench'])));
    }

    public function bench(): array
    {
        return array_values(array_filter((array) $this->members, fn ($m) => ! empty($m['isBench'])));
    }

    /** @return array<string, mixed> The shape the app and the website both read. */
    public function toApi(): array
    {
        $playing = $this->playingEleven();

        return [
            'id' => (string) $this->id,
            'name' => $this->name,
            'logo' => $this->logo_path ? MediaUrl::resolve($this->logo_path) : null,
            'members' => array_values((array) $this->members),
            'playing_count' => count($playing),
            'bench_count' => count($this->bench()),
            'squad_count' => count((array) $this->members),
        ];
    }
}
