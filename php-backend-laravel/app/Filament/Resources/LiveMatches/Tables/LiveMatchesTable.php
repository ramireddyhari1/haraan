<?php

namespace App\Filament\Resources\LiveMatches\Tables;

use App\Filament\Resources\LiveMatches\Actions\MatchActions;
use App\Filament\Resources\LiveMatches\LiveMatchResource;
use App\Models\LiveMatch;
use App\Models\User;
use Filament\Actions\ActionGroup;
use Filament\Actions\BulkActionGroup;
use Filament\Forms\Components\DatePicker;
use Filament\Tables\Columns\TextColumn;
use Filament\Tables\Filters\Filter;
use Filament\Tables\Filters\SelectFilter;
use Filament\Tables\Filters\TernaryFilter;
use Filament\Tables\Table;
use Illuminate\Database\Eloquent\Builder;
use Illuminate\Support\Facades\DB;

/**
 * Each row reads like a scorecard line — teams, sport, result, where and when — and opens
 * the match. Plain words, red only for a match left "Live" with nothing scored.
 */
class LiveMatchesTable
{
    public static function configure(Table $table): Table
    {
        return $table
            ->modifyQueryUsing(fn (Builder $query) => $query->with('user:id,name'))
            ->recordUrl(fn (LiveMatch $r): string => LiveMatchResource::getUrl('view', ['record' => $r]))
            ->columns([
                TextColumn::make('home')
                    ->label('Match')
                    ->weight('semibold')
                    ->formatStateUsing(fn (LiveMatch $r): string => MatchActions::name($r))
                    ->description(fn (LiveMatch $r): string => collect([
                        ucfirst(str_replace('_', ' ', (string) ($r->sport ?: 'cricket'))),
                        $r->competition,
                        $r->is_private ? 'private' : null,
                        $r->hidden_at ? 'hidden' : null,
                        $r->visibility === LiveMatch::VIS_FEATURED ? 'featured' : null,
                    ])->filter()->join(' · '))
                    ->searchable(['home', 'away', 'home_full', 'away_full', 'title', 'join_code']),
                TextColumn::make('status')
                    ->label('Result')
                    ->formatStateUsing(fn (LiveMatch $r): string => LiveMatchResource::stateOf($r)['label'])
                    ->description(fn (LiveMatch $r): ?string => LiveMatchResource::scoreLine($r))
                    ->extraAttributes(fn (LiveMatch $r): array => LiveMatchResource::stateOf($r)['key'] === 'stuck' ? ['class' => 'mvx-state-stuck'] : []),
                TextColumn::make('district')
                    ->label('Where')
                    ->formatStateUsing(fn (LiveMatch $r): string => $r->district ?: '—')
                    ->description(fn (LiveMatch $r): ?string => $r->venue ?: null)
                    ->placeholder('—')
                    ->sortable(),
                TextColumn::make('user.name')
                    ->label('Made by')
                    ->placeholder('—')
                    ->url(fn (LiveMatch $r): ?string => $r->user_id ? route('filament.control.resources.app-users.view', $r->user_id) : null),
                TextColumn::make('trust_level')
                    ->label('XP')
                    ->formatStateUsing(fn (LiveMatch $r): string => match (true) {
                        $r->verification_status === 'voided' => 'Removed',
                        $r->is_private => 'Private, none',
                        ! $r->isFinished() => '—',
                        $r->verification_status === 'pending' => 'Waiting for captains',
                        default => ucfirst((string) ($r->trust_level ?: 'low')).' trust'.($r->is_ranked ? ' · ranked' : ''),
                    })
                    ->toggleable(isToggledHiddenByDefault: true),
                TextColumn::make('created_at')
                    ->label('Made')
                    ->date('j M Y')
                    ->tooltip(fn (LiveMatch $r): ?string => $r->updated_at ? 'Last change '.$r->updated_at->diffForHumans() : null)
                    ->sortable(),
            ])
            ->defaultSort('updated_at', 'desc')
            ->filters([
                SelectFilter::make('sport')
                    ->options(fn (): array => LiveMatch::query()->selectRaw('lower(sport) s')->whereNotNull('sport')->distinct()->orderBy('s')
                        ->pluck('s')->mapWithKeys(fn ($s): array => [$s => ucfirst(str_replace('_', ' ', (string) $s))])->all())
                    ->query(fn (Builder $query, array $data): Builder => filled($data['value'] ?? null)
                        ? $query->whereRaw('lower(sport) = ?', [$data['value']]) : $query),
                SelectFilter::make('state')
                    ->label('State')
                    ->options([
                        'live' => 'Live', 'stuck' => 'Stuck live', 'scheduled' => 'Not started',
                        'finished' => 'Finished', 'abandoned' => 'Abandoned',
                    ])
                    ->query(fn (Builder $query, array $data): Builder => filled($data['value'] ?? null)
                        ? LiveMatchResource::applyState($query, (string) $data['value']) : $query),
                SelectFilter::make('district')
                    ->options(fn (): array => LiveMatch::query()->whereNotNull('district')->distinct()->orderBy('district')
                        ->pluck('district', 'district')->all())
                    ->searchable(),
                SelectFilter::make('user_id')
                    ->label('Player (made or played in)')
                    ->searchable()
                    ->getSearchResultsUsing(fn (string $search): array => User::query()
                        ->where(fn ($q) => $q->where('name', 'like', "%{$search}%")->orWhere('phone', 'like', "%{$search}%")->orWhere('username', 'like', "%{$search}%"))
                        ->limit(20)->pluck('name', 'id')->all())
                    ->getOptionLabelUsing(fn ($value): ?string => User::find($value)?->name)
                    ->query(function (Builder $query, array $data): Builder {
                        if (! filled($data['value'] ?? null)) {
                            return $query;
                        }
                        $userId = (int) $data['value'];
                        $playerId = User::find($userId)?->player_id;

                        return $query->where(function (Builder $q) use ($userId, $playerId): void {
                            $q->where('user_id', $userId);
                            if ($playerId) {
                                $q->orWhereIn('id', DB::table('player_match_stats')->where('player_id', $playerId)->select('match_id'));
                            }
                        });
                    }),
                TernaryFilter::make('is_private')->label('Private'),
                TernaryFilter::make('is_ranked')->label('Ranked'),
                SelectFilter::make('verification_status')
                    ->label('Result checked')
                    ->options(['pending' => 'Waiting for captains', 'settled' => 'Settled', 'expired' => 'Captains never confirmed', 'voided' => 'XP removed']),
                SelectFilter::make('visibility')
                    ->label('Featured')
                    ->options([LiveMatch::VIS_FEATURED => 'Featured', LiveMatch::VIS_LOCAL => 'Not featured']),
                Filter::make('made')
                    ->label('Made between')
                    ->schema([DatePicker::make('from')->label('Made from'), DatePicker::make('until')->label('Made until')])
                    ->query(fn (Builder $query, array $data): Builder => $query
                        ->when($data['from'] ?? null, fn (Builder $q, $d) => $q->whereDate('created_at', '>=', $d))
                        ->when($data['until'] ?? null, fn (Builder $q, $d) => $q->whereDate('created_at', '<=', $d))),
            ])
            ->recordActions([
                ActionGroup::make([
                    ActionGroup::make([
                        MatchActions::finish(),
                        MatchActions::abandon(),
                        MatchActions::reopen(),
                        MatchActions::edit(),
                    ])->dropdown(false),
                    ActionGroup::make([
                        MatchActions::hide(),
                        MatchActions::unhide(),
                        MatchActions::feature(),
                        MatchActions::privacy(),
                    ])->dropdown(false),
                    ActionGroup::make([
                        MatchActions::setTrust(),
                        MatchActions::removeXp(),
                        MatchActions::restoreXp(),
                    ])->dropdown(false),
                    ActionGroup::make([
                        MatchActions::whatsappCreator(),
                        MatchActions::openOnWebsite(),
                        MatchActions::delete(),
                    ])->dropdown(false),
                ])->icon('heroicon-m-ellipsis-horizontal')->tooltip('Actions'),
            ])
            ->toolbarActions([
                BulkActionGroup::make(MatchActions::bulk()),
            ])
            ->emptyStateHeading('No matches here')
            ->emptyStateDescription('Matches are made and scored in the Haraan app.');
    }
}
