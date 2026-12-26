<?php

namespace App\Filament\Resources\LiveMatches;

use App\Filament\Concerns\ScopesToOrganization;
use App\Filament\Resources\LiveMatches\Pages\ListLiveMatches;
use App\Filament\Resources\LiveMatches\Pages\ScoreLiveMatch;
use App\Filament\Resources\LiveMatches\Pages\ViewLiveMatch;
use App\Filament\Resources\LiveMatches\RelationManagers\JoinRequestsRelationManager;
use App\Filament\Resources\LiveMatches\Tables\LiveMatchesTable;
use App\Models\LiveMatch;
use BackedEnum;
use Filament\Resources\Resource;
use Filament\Tables\Table;
use Illuminate\Database\Eloquent\Builder;

/**
 * Player-made matches. They are created and scored in the app; /control is where Haraan
 * fixes them (finish, abandon, reopen, rename), decides what they are worth (trust, XP)
 * and who sees them (hide, private, feature). See Actions\MatchActions.
 */
class LiveMatchResource extends Resource
{
    use ScopesToOrganization;

    protected static ?string $model = LiveMatch::class;

    protected static string|BackedEnum|null $navigationIcon = 'heroicon-o-trophy';

    protected static ?string $cluster = \App\Filament\Clusters\GameHub\GameHubCluster::class;

    protected static ?int $navigationSort = 3;

    protected static ?string $modelLabel = 'Match';

    protected static ?string $pluralModelLabel = 'Matches';

    protected static ?string $recordTitleAttribute = 'title';

    /** A match "Live" with nothing scored for this long is flagged in red. */
    public const STUCK_AFTER_HOURS = 3;

    public static function canAccess(): bool
    {
        return auth()->user()?->canManage('gamehub') ?? false;
    }

    public static function canCreate(): bool
    {
        return false; // made in the app
    }

    public static function canEdit($record): bool
    {
        return false; // fixes go through the match page's actions, each logged
    }

    public static function canDelete($record): bool
    {
        return false; // MatchActions::delete() — super admin, with a reason
    }

    public static function canDeleteAny(): bool
    {
        return false;
    }

    public static function table(Table $table): Table
    {
        return LiveMatchesTable::configure($table);
    }

    public static function getRelations(): array
    {
        return [JoinRequestsRelationManager::class];
    }

    public static function getPages(): array
    {
        return [
            'index' => ListLiveMatches::route('/'),
            'view' => ViewLiveMatch::route('/{record}'),
            'score' => ScoreLiveMatch::route('/{record}/score'),
        ];
    }

    // ── One reading of a match's state, used by the list, the page and the views line ──

    /** @return array{key: string, label: string} */
    public static function stateOf(LiveMatch $m): array
    {
        $s = strtolower(trim((string) $m->status));

        return match (true) {
            $m->isFinished() || LiveMatch::statusMeansFinished($m->status) => [
                'key' => 'finished',
                'label' => in_array($s, ['completed', 'finished', ''], true) ? 'Finished' : (string) $m->status,
            ],
            $s === 'abandoned' => ['key' => 'abandoned', 'label' => 'Abandoned'],
            in_array($s, ['live', 'in_progress'], true) && $m->updated_at?->lt(now()->subHours(self::STUCK_AFTER_HOURS)) => [
                'key' => 'stuck', 'label' => 'Stuck · no scoring for '.$m->updated_at->diffForHumans(null, true, true),
            ],
            in_array($s, ['live', 'in_progress'], true) => ['key' => 'live', 'label' => 'Live'],
            default => ['key' => 'scheduled', 'label' => $m->scheduled_at
                ? 'Starts '.\App\Support\BusinessClock::local($m->scheduled_at)->format('j M, g:i A')
                : 'Not started'],
        };
    }

    public static function scoreLine(LiveMatch $m): ?string
    {
        $h = trim((string) $m->home_score);
        $a = trim((string) $m->away_score);
        if (($h !== '' && $h !== '0') || ($a !== '' && $a !== '0')) {
            return ($m->home ?: 'Team 1').' '.($h ?: '0').' · '.($m->away ?: 'Team 2').' '.($a ?: '0');
        }
        $t = trim((string) $m->score_text);

        return $t !== '' && $t !== '0/0' ? $t : null;
    }

    /** Query scopes for the views line and the State filter. */
    public static function applyState(Builder $q, string $state): Builder
    {
        $live = fn (Builder $b) => $b->whereNull('completed_at')->whereRaw("lower(status) in ('live','in_progress')");

        return match ($state) {
            'live' => $live($q),
            'stuck' => $live($q)->where('updated_at', '<', now()->subHours(self::STUCK_AFTER_HOURS)),
            'finished' => $q->whereNotNull('completed_at'),
            'abandoned' => $q->whereNull('completed_at')->whereRaw("lower(status) = 'abandoned'"),
            'scheduled' => $q->whereNull('completed_at')->whereRaw("lower(coalesce(status,'')) not in ('live','in_progress','abandoned')")
                ->where(fn (Builder $b) => $b->whereNull('status')->orWhere(fn (Builder $c) => $c
                    ->whereRaw("lower(status) not like '% won %'")->whereRaw("lower(status) not in ('completed','finished','match tied','no result')"))),
            'private' => $q->where('is_private', true),
            'hidden' => $q->whereNotNull('hidden_at'),
            'xp_removed' => $q->where('verification_status', 'voided'),
            default => $q,
        };
    }
}
