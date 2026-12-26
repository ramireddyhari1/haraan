<?php

declare(strict_types=1);

namespace App\Filament\Resources\LiveMatches\Actions;

use App\Events\MatchUpdated;
use App\Models\AdminAction;
use App\Models\LiveMatch;
use App\Models\MatchXpLedger;
use App\Models\User;
use App\Services\MatchCommentary;
use App\Services\MatchCompletion;
use App\Services\MatchVerificationService;
use App\Services\PlayerXpLedgerService;
use App\Support\AdminWhatsApp;
use Filament\Actions\Action;
use Filament\Actions\BulkAction;
use Filament\Forms\Components\DateTimePicker;
use Filament\Forms\Components\Radio;
use Filament\Forms\Components\Select;
use Filament\Forms\Components\TextInput;
use Filament\Forms\Components\Textarea;
use Filament\Notifications\Notification;
use Illuminate\Database\Eloquent\Collection;
use Illuminate\Support\Facades\DB;

/**
 * Everything Haraan can do to a match from /control (2026-12-17). Matches are made and
 * scored in the app; these are the fixes, moderation and money-of-the-game (XP) calls
 * that only Haraan makes. Every one is written to the admin log.
 */
final class MatchActions
{
    public const TRUST = [
        'low' => 'Low — nobody confirmed it',
        'medium' => 'Medium — both captains confirmed',
        'high' => 'High — an organiser checked it',
        'verified' => 'Verified — Haraan checked it',
    ];

    // ── Result ──────────────────────────────────────────────────────────────

    public static function finish(): Action
    {
        return Action::make('finishMatch')
            ->label('Finish with a result')
            ->icon('heroicon-m-flag')
            ->color('gray')
            ->visible(fn (LiveMatch $record): bool => self::canManage() && ! $record->isFinished())
            ->modalHeading(fn (LiveMatch $record): string => 'Finish '.self::name($record))
            ->modalDescription('Stats, careers, the leaderboard and rewards update from it, exactly as when the scorer finishes.')
            ->modalSubmitActionLabel('Finish match')
            ->schema(fn (LiveMatch $record): array => [
                Radio::make('outcome')->label('Result')->required()->default('home')
                    ->options([
                        'home' => ($record->home ?: 'Home').' won',
                        'away' => ($record->away ?: 'Away').' won',
                        'tied' => 'Match tied',
                        'none' => 'No result',
                        'custom' => 'Write the result line',
                    ])->live(),
                TextInput::make('line')->label('Result line')->maxLength(120)
                    ->placeholder(($record->home ?: 'Home').' won by 3 wickets')
                    ->visible(fn ($get): bool => $get('outcome') === 'custom')
                    ->required(fn ($get): bool => $get('outcome') === 'custom'),
            ])
            ->action(function (LiveMatch $record, array $data): void {
                $line = match ($data['outcome']) {
                    'home' => ($record->home ?: 'Home').' won',
                    'away' => ($record->away ?: 'Away').' won',
                    'tied' => 'Match tied',
                    'none' => 'No result',
                    default => trim((string) $data['line']),
                };
                $before = $record->status;
                app(MatchCompletion::class)->finish($record, $line);
                AdminAction::log('match.finished', ['result' => $line, 'status_before' => $before], $record);
                Notification::make()->success()->title('Finished: '.$line)->send();
            });
    }

    public static function abandon(): Action
    {
        return Action::make('abandon')
            ->label('Mark abandoned')
            ->icon('heroicon-m-no-symbol')
            ->color('gray')
            ->visible(fn (LiveMatch $record): bool => self::canManage() && ! $record->isFinished() && ! $record->isAbandoned())
            ->requiresConfirmation()
            ->modalHeading(fn (LiveMatch $record): string => 'Abandon '.self::name($record).'?')
            ->modalDescription('It leaves the Live tab and never counts for stats, XP or rewards. You can reopen it later.')
            ->modalSubmitActionLabel('Mark abandoned')
            ->action(function (LiveMatch $record): void {
                self::abandonOne($record);
                Notification::make()->success()->title('Marked abandoned')->send();
            });
    }

    public static function reopen(): Action
    {
        return Action::make('reopen')
            ->label('Reopen for scoring')
            ->icon('heroicon-m-arrow-uturn-left')
            ->color('gray')
            ->visible(fn (LiveMatch $record): bool => self::canManage() && ($record->isFinished() || $record->isAbandoned()))
            ->requiresConfirmation()
            ->modalHeading(fn (LiveMatch $record): string => 'Reopen '.self::name($record).'?')
            ->modalDescription(fn (LiveMatch $record): string => $record->isFinished()
                ? 'It goes back to Live so the scorer can carry on. Its player stats come off careers and the leaderboard until it is finished again. XP already given stays until then.'
                : 'It goes back to Live so the scorer can carry on.')
            ->modalSubmitActionLabel('Reopen')
            ->action(function (LiveMatch $record): void {
                $before = $record->status;
                $wasFinished = $record->isFinished();
                $record->status = 'Live';
                if ($wasFinished) {
                    app(MatchCompletion::class)->reopen($record); // saves, clears completed_at
                } else {
                    $record->save();
                }
                MatchUpdated::dispatch($record->id);
                AdminAction::log('match.reopened', ['status_before' => $before], $record);
                Notification::make()->success()->title('Back to Live')->send();
            });
    }

    public static function edit(): Action
    {
        return Action::make('editMatch')
            ->label('Edit names')
            ->icon('heroicon-m-pencil-square')
            ->color('gray')
            ->visible(fn (): bool => self::canManage())
            ->modalHeading(fn (LiveMatch $record): string => 'Edit '.self::name($record))
            ->modalDescription('For a wrong or offensive name, or a mistyped result. The score itself is changed by the scorer in the app.')
            ->modalSubmitActionLabel('Save')
            ->fillForm(fn (LiveMatch $record): array => $record->only([
                'title', 'home', 'away', 'home_full', 'away_full', 'competition', 'venue', 'district', 'scheduled_at', 'status',
            ]))
            ->schema(fn (LiveMatch $record): array => array_values(array_filter([
                TextInput::make('title')->label('Match title')->maxLength(120),
                TextInput::make('home')->label('Team 1 short name')->required()->maxLength(40),
                TextInput::make('home_full')->label('Team 1 full name')->maxLength(80),
                TextInput::make('away')->label('Team 2 short name')->required()->maxLength(40),
                TextInput::make('away_full')->label('Team 2 full name')->maxLength(80),
                TextInput::make('competition')->label('Format')->maxLength(80),
                TextInput::make('venue')->label('Ground')->maxLength(120),
                TextInput::make('district')->label('District')->maxLength(80),
                $record->isFinished() ? null : DateTimePicker::make('scheduled_at')->label('Starts at')->seconds(false)->timezone(\App\Support\BusinessClock::zone()),
                $record->isFinished()
                    ? TextInput::make('status')->label('Result line')->required()->maxLength(120)
                        ->helperText('What the match card shows, e.g. "Power won by 2 wickets".')
                    : null,
            ])))
            ->action(function (LiveMatch $record, array $data): void {
                $changes = [];
                foreach ($data as $k => $v) {
                    $old = $record->getAttribute($k);
                    $oldS = $old instanceof \DateTimeInterface ? $old->format('Y-m-d H:i') : (string) $old;
                    $newS = $v instanceof \DateTimeInterface ? $v->format('Y-m-d H:i') : (string) $v;
                    if ($k === 'scheduled_at' && $v !== null) {
                        $newS = \Illuminate\Support\Carbon::parse($v)->format('Y-m-d H:i');
                    }
                    if ($oldS !== $newS) {
                        $changes[$k] = ['from' => $oldS, 'to' => $newS];
                    }
                }
                if ($changes === []) {
                    Notification::make()->title('Nothing changed')->send();

                    return;
                }
                $record->fill($data)->save();
                app(MatchCompletion::class)->refreshAfterCorrection($record);
                MatchUpdated::dispatch($record->id);
                AdminAction::log('match.edited', ['changes' => $changes], $record);
                Notification::make()->success()->title('Saved')->send();
            });
    }

    // ── XP and trust ────────────────────────────────────────────────────────

    public static function setTrust(): Action
    {
        return Action::make('setTrust')
            ->label('Set trust')
            ->icon('heroicon-m-shield-check')
            ->color('gray')
            ->visible(fn (LiveMatch $record): bool => self::isSuper() && $record->isFinished() && ! $record->is_private
                && $record->verification_status !== 'voided')
            ->modalHeading('How much do we trust this result?')
            ->modalDescription('Trust sets how much XP the players get, and Medium or higher can make it a ranked match. XP is worked out again straight away.')
            ->modalSubmitActionLabel('Save and redo XP')
            ->fillForm(fn (LiveMatch $record): array => ['trust' => $record->trust_level ?: 'low'])
            ->schema([
                Radio::make('trust')->label('Trust')->required()->options(self::TRUST),
                Textarea::make('note')->label('Why')->rows(2)->maxLength(255),
            ])
            ->action(function (LiveMatch $record, array $data): void {
                $before = ['trust' => $record->trust_level, 'ranked' => (bool) $record->is_ranked, 'xp' => self::xpTotal($record)];
                // settle() never lowers trust; writing the level first lets Haraan lower it too.
                $record->forceFill(['trust_level' => $data['trust']])->save();
                $m = MatchVerificationService::settle($record, (string) $data['trust']);
                AdminAction::log('match.trust_set', [
                    'before' => $before,
                    'after' => ['trust' => $m->trust_level, 'ranked' => (bool) $m->is_ranked, 'xp' => self::xpTotal($m)],
                    'note' => $data['note'] ?? null,
                ], $record);
                Notification::make()->success()->title('Trust set to '.ucfirst((string) $m->trust_level))
                    ->body(($m->is_ranked ? 'Ranked' : 'Not ranked').' · '.number_format(self::xpTotal($m)).' XP given')->send();
            });
    }

    public static function removeXp(): Action
    {
        return Action::make('removeXp')
            ->label('Remove XP')
            ->icon('heroicon-m-minus-circle')
            ->color('danger')
            ->visible(fn (LiveMatch $record): bool => self::isSuper() && $record->verification_status !== 'voided'
                && ($record->isFinished() || MatchXpLedger::where('match_id', $record->id)->exists()))
            ->requiresConfirmation()
            ->modalHeading(fn (LiveMatch $record): string => 'Remove the XP from '.self::name($record).'?')
            ->modalDescription(fn (LiveMatch $record): string => 'For a fake or cheated match. '
                .number_format(self::xpTotal($record)).' XP comes off '.self::xpPlayers($record).' players and the leaderboard. '
                .'The scorecard stays, and nothing can give it XP again until you restore it.')
            ->modalSubmitActionLabel('Remove XP')
            ->schema([Textarea::make('reason')->label('Reason')->required()->rows(2)->maxLength(255)])
            ->action(function (LiveMatch $record, array $data): void {
                $xp = self::xpTotal($record);
                $n = self::voidXp($record);
                AdminAction::log('match.xp_removed', ['xp' => $xp, 'players' => $n, 'reason' => $data['reason']], $record);
                Notification::make()->success()->title('XP removed')->body(number_format($xp).' XP from '.$n.' players')->send();
            });
    }

    public static function restoreXp(): Action
    {
        return Action::make('restoreXp')
            ->label('Give XP back')
            ->icon('heroicon-m-arrow-path')
            ->color('gray')
            ->visible(fn (LiveMatch $record): bool => self::isSuper() && $record->verification_status === 'voided')
            ->requiresConfirmation()
            ->modalHeading('Give this match its XP back?')
            ->modalDescription('XP is worked out again at its trust level, as if it had never been removed.')
            ->modalSubmitActionLabel('Give XP back')
            ->action(function (LiveMatch $record): void {
                $record->forceFill(['verification_status' => 'settled'])->save();
                $m = MatchVerificationService::settle($record, (string) ($record->trust_level ?: 'low'));
                AdminAction::log('match.xp_restored', ['xp' => self::xpTotal($m)], $record);
                Notification::make()->success()->title('XP given back')->body(number_format(self::xpTotal($m)).' XP')->send();
            });
    }

    // ── Who sees it ─────────────────────────────────────────────────────────

    public static function hide(): Action
    {
        return Action::make('hide')
            ->label('Hide from the app')
            ->icon('heroicon-m-eye-slash')
            ->color('danger')
            ->visible(fn (LiveMatch $record): bool => self::canManage() && $record->hidden_at === null)
            ->requiresConfirmation()
            ->modalHeading(fn (LiveMatch $record): string => 'Hide '.self::name($record).'?')
            ->modalDescription('It leaves the feed, the website and search for everyone except the players in it. Scorecard, stats and XP stay. You can show it again any time.')
            ->modalSubmitActionLabel('Hide')
            ->schema([Textarea::make('reason')->label('Reason')->required()->rows(2)->maxLength(255)])
            ->action(function (LiveMatch $record, array $data): void {
                self::hideOne($record, (string) $data['reason']);
                Notification::make()->success()->title('Hidden from the app')->send();
            });
    }

    public static function unhide(): Action
    {
        return Action::make('unhide')
            ->label('Show in the app again')
            ->icon('heroicon-m-eye')
            ->color('gray')
            ->visible(fn (LiveMatch $record): bool => self::canManage() && $record->hidden_at !== null)
            ->requiresConfirmation()
            ->modalHeading('Show this match in the app again?')
            ->modalSubmitActionLabel('Show it')
            ->action(function (LiveMatch $record): void {
                self::unhideOne($record);
                Notification::make()->success()->title('Showing in the app again')->send();
            });
    }

    public static function privacy(): Action
    {
        return Action::make('togglePrivate')
            ->label(fn (LiveMatch $record): string => $record->is_private ? 'Make public' : 'Make private')
            ->icon(fn (LiveMatch $record): string => $record->is_private ? 'heroicon-m-globe-alt' : 'heroicon-m-lock-closed')
            ->color('gray')
            ->visible(fn (): bool => self::isSuper())
            ->requiresConfirmation()
            ->modalHeading(fn (LiveMatch $record): string => $record->is_private ? 'Make this match public?' : 'Make this match private?')
            ->modalDescription(fn (LiveMatch $record): string => $record->is_private
                ? 'Everyone can see it in the feed. If it is finished and settled, its players get XP for it.'
                : 'Only the players in it and people with its code can see it. Private matches never give XP, so any XP it gave is taken back.')
            ->action(function (LiveMatch $record): void {
                $toPrivate = ! $record->is_private;
                $record->is_private = $toPrivate;
                if ($toPrivate) {
                    $record->join_code ??= self::newJoinCode();
                    $record->is_ranked = false;
                    $record->visibility = LiveMatch::VIS_LOCAL;
                    $record->save();
                    self::clearXp($record);
                } else {
                    $record->save();
                    if (in_array($record->verification_status, ['settled', 'expired'], true)) {
                        MatchVerificationService::settle($record, (string) ($record->trust_level ?: 'low'));
                    }
                }
                MatchUpdated::dispatch($record->id);
                AdminAction::log($toPrivate ? 'match.made_private' : 'match.made_public', [], $record);
                Notification::make()->success()->title($toPrivate ? 'Now private' : 'Now public')->send();
            });
    }

    public static function feature(): Action
    {
        return Action::make('toggleVisibility')
            ->label(fn (LiveMatch $r): string => $r->visibility === LiveMatch::VIS_FEATURED ? 'Stop featuring' : 'Feature everywhere')
            ->icon(fn (LiveMatch $r): string => $r->visibility === LiveMatch::VIS_FEATURED ? 'heroicon-m-arrow-uturn-left' : 'heroicon-m-megaphone')
            ->color('gray')
            ->visible(fn (LiveMatch $r): bool => self::isSuper() && ! $r->is_private && $r->hidden_at === null)
            ->requiresConfirmation()
            ->modalHeading(fn (LiveMatch $r): string => $r->visibility === LiveMatch::VIS_FEATURED
                ? 'Stop featuring this match?' : 'Feature this match everywhere?')
            ->modalDescription(fn (LiveMatch $r): string => $r->visibility === LiveMatch::VIS_FEATURED
                ? 'It goes back to its own district only.'
                : 'It shows in every player\'s Featured list, whatever their district.')
            ->action(function (LiveMatch $r): void {
                self::setFeatured($r, $r->visibility !== LiveMatch::VIS_FEATURED);
            });
    }

    public static function joining(): Action
    {
        return Action::make('toggleJoining')
            ->label(fn (LiveMatch $r): string => $r->open_to_join ? 'Stop taking players' : 'Take players again')
            ->icon('heroicon-m-user-plus')
            ->color('gray')
            ->visible(fn (LiveMatch $r): bool => self::canManage() && ! $r->isFinished()
                && ($r->open_to_join || (int) $r->slots_needed > 0))
            ->requiresConfirmation()
            ->action(function (LiveMatch $r): void {
                $r->forceFill(['open_to_join' => ! $r->open_to_join])->save();
                MatchUpdated::dispatch($r->id);
                AdminAction::log($r->open_to_join ? 'match.joining_opened' : 'match.joining_closed', [], $r);
                Notification::make()->success()->title($r->open_to_join ? 'Taking players' : 'No longer taking players')->send();
            });
    }

    // ── People ──────────────────────────────────────────────────────────────

    public static function transfer(): Action
    {
        return Action::make('transferOwner')
            ->label('Give to another scorer')
            ->icon('heroicon-m-arrows-right-left')
            ->color('gray')
            ->visible(fn (): bool => self::isSuper())
            ->modalHeading('Who should own and score this match?')
            ->modalDescription('The new owner can score, finish and edit it in the app. The old one no longer can.')
            ->modalSubmitActionLabel('Give it to them')
            ->schema([
                Select::make('user_id')->label('New owner')->required()->searchable()
                    ->getSearchResultsUsing(fn (string $search): array => User::query()
                        ->whereRaw("upper(role) in ('USER','PLAYER','MEMBER')")
                        ->where(fn ($q) => $q->where('name', 'like', "%{$search}%")
                            ->orWhere('phone', 'like', "%{$search}%")
                            ->orWhere('email', 'like', "%{$search}%")
                            ->orWhere('username', 'like', "%{$search}%"))
                        ->limit(20)->get()
                        ->mapWithKeys(fn (User $u): array => [$u->id => $u->name.($u->phone ? ' · '.$u->phone : '')])->all())
                    ->getOptionLabelUsing(fn ($value): ?string => User::find($value)?->name),
            ])
            ->action(function (LiveMatch $record, array $data): void {
                $from = $record->user_id;
                $record->forceFill(['user_id' => (int) $data['user_id']])->save();
                MatchUpdated::dispatch($record->id);
                AdminAction::log('match.owner_changed', ['from' => $from, 'to' => (int) $data['user_id']], $record);
                Notification::make()->success()->title('Now owned by '.(User::find($data['user_id'])?->name ?? 'them'))->send();
            });
    }

    public static function whatsappCreator(): Action
    {
        return Action::make('whatsappCreator')
            ->label('WhatsApp the creator')
            ->icon('heroicon-m-chat-bubble-oval-left')
            ->color('gray')
            ->visible(fn (LiveMatch $r): bool => self::canManage() && $r->user !== null && AdminWhatsApp::number($r->user) !== null)
            ->modalHeading(fn (LiveMatch $r): string => 'WhatsApp to '.$r->user?->name)
            ->modalDescription(fn (LiveMatch $r): string => 'To +'.AdminWhatsApp::number($r->user).', from Haraan\'s WhatsApp number. '.AdminWhatsApp::explain($r->user))
            ->modalSubmitAction(fn (Action $action, LiveMatch $r) => AdminWhatsApp::mode($r->user) === AdminWhatsApp::MODE_BLOCKED ? false : $action)
            ->modalSubmitActionLabel('Send')
            ->fillForm(fn (LiveMatch $r): array => ['message' => 'About your match '.self::name($r).': '])
            ->schema(fn (LiveMatch $r): array => AdminWhatsApp::mode($r->user) === AdminWhatsApp::MODE_BLOCKED ? [] : [
                Textarea::make('message')->label('Message')->required()->rows(5)->maxLength(900),
            ])
            ->action(function (LiveMatch $r, array $data, Action $action): void {
                if (AdminWhatsApp::send($r->user, (string) ($data['message'] ?? ''), auth()->user()) === null) {
                    Notification::make()->danger()->title('Not sent')->body('Platform → Messaging shows why.')->send();
                    $action->halt();
                }
                AdminAction::log('match.creator_messaged', [], $r);
                Notification::make()->success()->title('Sent on WhatsApp')->send();
            });
    }

    public static function stopCommentary(): Action
    {
        return Action::make('stopCommentary')
            ->label('Take commentary off air')
            ->icon('heroicon-m-microphone')
            ->color('danger')
            ->visible(fn (LiveMatch $r): bool => self::canManage()
                && \App\Models\MatchCommentarySession::query()->open()->where('match_id', $r->id)->exists())
            ->requiresConfirmation()
            ->modalDescription('Listeners drop at once and the scorer is told Haraan took it off air.')
            ->action(function (LiveMatch $r): void {
                $s = app(MatchCommentary::class)->current($r);
                if ($s !== null) {
                    app(MatchCommentary::class)->end($s, 'admin', auth()->user());
                    AdminAction::log('match.commentary_stopped', ['session_id' => $s->id], $r);
                }
                Notification::make()->success()->title('Off air')->send();
            });
    }

    public static function openOnWebsite(): Action
    {
        return Action::make('openOnWebsite')
            ->label('Open on haraan.app')
            ->icon('heroicon-m-arrow-top-right-on-square')
            ->color('gray')
            ->url(fn (LiveMatch $r): string => route('site.gamehub.actionboard.match', $r->id))
            ->openUrlInNewTab();
    }

    public static function delete(): Action
    {
        return Action::make('deleteMatch')
            ->label('Delete for good')
            ->icon('heroicon-m-trash')
            ->color('danger')
            ->visible(fn (): bool => self::isSuper())
            ->requiresConfirmation()
            ->modalHeading(fn (LiveMatch $r): string => 'Delete '.self::name($r).' for good?')
            ->modalDescription('The match, its ball-by-ball, player stats and XP are gone and can\'t be brought back. To just take it off the app, use Hide instead.')
            ->modalSubmitActionLabel('Delete for good')
            ->schema([Textarea::make('reason')->label('Reason')->required()->rows(2)->maxLength(255)])
            ->action(function (LiveMatch $r, array $data): void {
                self::deleteOne($r, (string) $data['reason']);
                Notification::make()->success()->title('Deleted')->send();
            })
            ->successRedirectUrl(fn (): string => \App\Filament\Resources\LiveMatches\LiveMatchResource::getUrl('index'));
    }

    // ── Bulk ────────────────────────────────────────────────────────────────

    /** @return array<int, BulkAction> */
    public static function bulk(): array
    {
        return [
            BulkAction::make('bulkAbandon')->label('Mark abandoned')->icon('heroicon-m-no-symbol')
                ->visible(fn (): bool => self::canManage())
                ->requiresConfirmation()
                ->modalDescription('Finished matches in the selection are left alone.')
                ->action(function (Collection $records): void {
                    $n = 0;
                    foreach ($records as $m) {
                        if (! $m->isFinished() && ! $m->isAbandoned()) {
                            self::abandonOne($m);
                            $n++;
                        }
                    }
                    Notification::make()->success()->title($n.' marked abandoned')->send();
                })->deselectRecordsAfterCompletion(),
            BulkAction::make('bulkHide')->label('Hide from the app')->icon('heroicon-m-eye-slash')
                ->visible(fn (): bool => self::canManage())
                ->requiresConfirmation()
                ->schema([Textarea::make('reason')->label('Reason')->required()->rows(2)->maxLength(255)])
                ->action(function (Collection $records, array $data): void {
                    $records->each(fn (LiveMatch $m) => $m->hidden_at === null ? self::hideOne($m, (string) $data['reason']) : null);
                    Notification::make()->success()->title($records->count().' hidden')->send();
                })->deselectRecordsAfterCompletion(),
            BulkAction::make('bulkUnhide')->label('Show in the app again')->icon('heroicon-m-eye')
                ->visible(fn (): bool => self::canManage())
                ->requiresConfirmation()
                ->action(function (Collection $records): void {
                    $records->each(fn (LiveMatch $m) => $m->hidden_at !== null ? self::unhideOne($m) : null);
                    Notification::make()->success()->title('Showing again')->send();
                })->deselectRecordsAfterCompletion(),
            BulkAction::make('bulkCsv')->label('Download CSV')->icon('heroicon-m-arrow-down-tray')
                ->action(fn (Collection $records) => response()->streamDownload(function () use ($records): void {
                    $out = fopen('php://output', 'w');
                    fputcsv($out, ['id', 'sport', 'team 1', 'team 2', 'format', 'status', 'finished', 'score', 'district', 'ground',
                        'creator', 'private', 'hidden', 'trust', 'ranked', 'xp', 'created']);
                    foreach ($records as $m) {
                        fputcsv($out, [$m->id, $m->sport, $m->home_full ?: $m->home, $m->away_full ?: $m->away, $m->competition,
                            $m->status, $m->completed_at?->format('Y-m-d H:i'), $m->score_text, $m->district, $m->venue,
                            $m->user?->name, $m->is_private ? 'yes' : '', $m->hidden_at ? 'yes' : '', $m->trust_level,
                            $m->is_ranked ? 'yes' : '', self::xpTotal($m), $m->created_at?->format('Y-m-d H:i')]);
                    }
                    fclose($out);
                }, 'haraan-matches-'.now()->format('Y-m-d').'.csv')),
            BulkAction::make('bulkDelete')->label('Delete for good')->icon('heroicon-m-trash')->color('danger')
                ->visible(fn (): bool => self::isSuper())
                ->requiresConfirmation()
                ->modalDescription('Scorecards, stats and XP are gone for good. To just take them off the app, use Hide.')
                ->schema([Textarea::make('reason')->label('Reason')->required()->rows(2)->maxLength(255)])
                ->action(function (Collection $records, array $data): void {
                    $records->each(fn (LiveMatch $m) => self::deleteOne($m, (string) $data['reason']));
                    Notification::make()->success()->title($records->count().' deleted')->send();
                })->deselectRecordsAfterCompletion(),
        ];
    }

    // ── The work, shared by row, page and bulk ──────────────────────────────

    public static function abandonOne(LiveMatch $m): void
    {
        $before = $m->status;
        $m->forceFill(['status' => 'Abandoned', 'open_to_join' => false])->save();
        app(MatchCommentary::class)->endForMatch($m);
        MatchUpdated::dispatch($m->id);
        AdminAction::log('match.abandoned', ['status_before' => $before], $m);
    }

    public static function hideOne(LiveMatch $m, string $reason): void
    {
        $m->forceFill(['hidden_at' => now(), 'hidden_by' => auth()->id(), 'hidden_reason' => $reason,
            'visibility' => LiveMatch::VIS_LOCAL, 'featured_at' => null, 'featured_by' => null])->save();
        MatchUpdated::dispatch($m->id);
        AdminAction::log('match.hidden', ['reason' => $reason], $m);
    }

    public static function unhideOne(LiveMatch $m): void
    {
        $m->forceFill(['hidden_at' => null, 'hidden_by' => null, 'hidden_reason' => null])->save();
        MatchUpdated::dispatch($m->id);
        AdminAction::log('match.unhidden', [], $m);
    }

    public static function setFeatured(LiveMatch $m, bool $on): void
    {
        $m->forceFill($on
            ? ['visibility' => LiveMatch::VIS_FEATURED, 'featured_at' => now(), 'featured_by' => auth()->id()]
            : ['visibility' => LiveMatch::VIS_LOCAL, 'featured_at' => null, 'featured_by' => null])->save();
        AdminAction::log($on ? 'match.featured' : 'match.unfeatured', [], $m);
        Notification::make()->success()->title($on ? 'Featured everywhere' : 'Back to its district')->send();
    }

    public static function deleteOne(LiveMatch $m, string $reason): void
    {
        $players = self::clearXp($m, delete: false);
        AdminAction::log('match.deleted', [
            'reason' => $reason,
            'match' => self::name($m),
            'status' => $m->status,
            'creator_id' => $m->user_id,
        ], $m);
        $m->delete();
        foreach ($players as $pid) {
            PlayerXpLedgerService::reaggregatePlayerXp($pid);
        }
    }

    /** Take a match's XP away for good (until restored). Returns how many players it touched. */
    public static function voidXp(LiveMatch $m): int
    {
        $m->forceFill(['verification_status' => 'voided', 'is_ranked' => false])->save();

        return count(self::clearXp($m));
    }

    /**
     * Delete a match's XP rows and recount the players who had them.
     *
     * @return array<int, string> player ids
     */
    private static function clearXp(LiveMatch $m, bool $delete = true): array
    {
        $players = MatchXpLedger::where('match_id', $m->id)->distinct()->pluck('player_id')->filter()->map(fn ($p) => (string) $p)->values()->all();
        if ($delete) {
            MatchXpLedger::where('match_id', $m->id)->delete();
            foreach ($players as $pid) {
                PlayerXpLedgerService::reaggregatePlayerXp($pid);
            }
        }

        return $players;
    }

    public static function xpTotal(LiveMatch $m): int
    {
        return (int) MatchXpLedger::where('match_id', $m->id)->sum('xp');
    }

    public static function xpPlayers(LiveMatch $m): int
    {
        return MatchXpLedger::where('match_id', $m->id)->distinct()->count('player_id');
    }

    public static function name(LiveMatch $m): string
    {
        return trim(($m->home ?: 'Team 1').' vs '.($m->away ?: 'Team 2'));
    }

    private static function newJoinCode(): string
    {
        $alphabet = 'ABCDEFGHJKLMNPQRSTUVWXYZ23456789';
        do {
            $code = 'HRN-';
            for ($i = 0; $i < 4; $i++) {
                $code .= $alphabet[random_int(0, strlen($alphabet) - 1)];
            }
        } while (LiveMatch::where('join_code', $code)->exists());

        return $code;
    }

    public static function canManage(): bool
    {
        return auth()->user()?->canManage('gamehub') ?? false;
    }

    public static function isSuper(): bool
    {
        return auth()->user()?->isSuperAdmin() ?? false;
    }
}
