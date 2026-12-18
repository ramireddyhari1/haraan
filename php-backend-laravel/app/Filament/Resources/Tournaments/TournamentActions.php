<?php

declare(strict_types=1);

namespace App\Filament\Resources\Tournaments;

use App\Filament\Resources\LiveMatches\Actions\MatchActions;
use App\Models\AdminAction;
use App\Models\LiveMatch;
use App\Models\Tournament;
use App\Models\TournamentTeam;
use App\Models\User;
use App\Services\Tournaments\TournamentManager;
use App\Support\AdminWhatsApp;
use Filament\Actions\Action;
use Filament\Forms\Components\Select;
use Filament\Forms\Components\Textarea;
use Filament\Forms\Components\Toggle;
use Filament\Notifications\Notification;
use Illuminate\Support\Facades\DB;

/** The calls only Haraan makes on a tournament. Every one is written to the admin log. */
final class TournamentActions
{
    public static function hide(): Action
    {
        return Action::make('hideTournament')
            ->label('Hide from the app')
            ->icon('heroicon-m-eye-slash')
            ->color('danger')
            ->visible(fn (Tournament $record): bool => $record->hidden_at === null)
            ->modalDescription('It leaves the host\'s profile and its page for everyone but the host. Nothing is deleted; you can show it again.')
            ->schema([
                Textarea::make('reason')->label('Reason')->required()->rows(2)->maxLength(255),
                Toggle::make('hide_games')->label('Hide its games from the app too')->default(true)
                    ->helperText('Players in a game still see it, as with any hidden match.'),
            ])
            ->action(function (Tournament $record, array $data): void {
                $record->forceFill(['hidden_at' => now(), 'hidden_by' => auth()->id(), 'hidden_reason' => $data['reason']])->save();
                $games = 0;
                if (! empty($data['hide_games'])) {
                    foreach (LiveMatch::where('tournament_id', $record->id)->whereNull('hidden_at')->get() as $m) {
                        MatchActions::hideOne($m, 'Tournament hidden: '.$data['reason']);
                        $games++;
                    }
                }
                AdminAction::log('tournament.hidden', ['reason' => $data['reason'], 'games_hidden' => $games], $record);
                Notification::make()->success()->title('Hidden')->body($games ? $games.' games hidden too.' : null)->send();
            });
    }

    public static function unhide(): Action
    {
        return Action::make('unhideTournament')
            ->label('Show in the app again')
            ->icon('heroicon-m-eye')
            ->color('gray')
            ->visible(fn (Tournament $record): bool => $record->hidden_at !== null)
            ->requiresConfirmation()
            ->modalDescription('Its games hidden along with it come back too.')
            ->action(function (Tournament $record): void {
                $record->forceFill(['hidden_at' => null, 'hidden_by' => null, 'hidden_reason' => null])->save();
                $games = 0;
                foreach (LiveMatch::where('tournament_id', $record->id)->whereNotNull('hidden_at')->where('hidden_reason', 'like', 'Tournament hidden:%')->get() as $m) {
                    MatchActions::unhideOne($m);
                    $games++;
                }
                AdminAction::log('tournament.unhidden', ['games_shown' => $games], $record);
                Notification::make()->success()->title('Shown again')->send();
            });
    }

    public static function transfer(): Action
    {
        return Action::make('transferHost')
            ->label('Give to another host')
            ->icon('heroicon-m-arrows-right-left')
            ->color('gray')
            ->modalHeading('Who should run this tournament?')
            ->modalDescription('The new host manages teams and fixtures in the app and scores its games not yet started. Games already started stay with whoever is scoring them.')
            ->schema([
                Select::make('user_id')->label('New host')->required()->searchable()
                    ->getSearchResultsUsing(fn (string $search): array => TournamentForm::players($search))
                    ->getOptionLabelUsing(fn ($value): ?string => TournamentForm::playerLabel(User::find($value))),
            ])
            ->modalSubmitActionLabel('Give it to them')
            ->action(function (Tournament $record, array $data): void {
                $from = $record->user_id;
                $to = User::findOrFail((int) $data['user_id']);
                $moved = app(TournamentManager::class)->transfer($record, $to);
                AdminAction::log('tournament.host_changed', ['from' => $from, 'to' => $to->id, 'games_moved' => $moved], $record);
                Notification::make()->success()->title('Now run by '.$to->name)->body($moved.' upcoming '.($moved === 1 ? 'game' : 'games').' moved with it.')->send();
            });
    }

    public static function whatsappHost(): Action
    {
        return Action::make('whatsappHost')
            ->label('WhatsApp the host')
            ->icon('heroicon-m-chat-bubble-oval-left')
            ->color('gray')
            ->visible(fn (Tournament $r): bool => $r->user !== null && AdminWhatsApp::number($r->user) !== null)
            ->modalHeading(fn (Tournament $r): string => 'WhatsApp to '.$r->user?->name)
            ->modalDescription(fn (Tournament $r): string => 'To +'.AdminWhatsApp::number($r->user).', from Haraan\'s WhatsApp number. '.AdminWhatsApp::explain($r->user))
            ->modalSubmitAction(fn (Action $action, Tournament $r) => AdminWhatsApp::mode($r->user) === AdminWhatsApp::MODE_BLOCKED ? false : $action)
            ->modalSubmitActionLabel('Send')
            ->fillForm(fn (Tournament $r): array => ['message' => 'About your tournament '.$r->name.': '])
            ->schema(fn (Tournament $r): array => AdminWhatsApp::mode($r->user) === AdminWhatsApp::MODE_BLOCKED ? [] : [
                Textarea::make('message')->label('Message')->required()->rows(5)->maxLength(900),
            ])
            ->action(function (Tournament $r, array $data, Action $action): void {
                if (AdminWhatsApp::send($r->user, (string) ($data['message'] ?? ''), auth()->user()) === null) {
                    Notification::make()->danger()->title('Not sent')->body('Platform → Messaging shows why.')->send();
                    $action->halt();
                }
                AdminAction::log('tournament.host_messaged', [], $r);
                Notification::make()->success()->title('Sent on WhatsApp')->send();
            });
    }

    public static function delete(): Action
    {
        return Action::make('deleteTournament')
            ->label('Delete for good')
            ->icon('heroicon-m-trash')
            ->color('danger')
            ->visible(fn (): bool => MatchActions::isSuper())
            ->modalHeading(fn (Tournament $r): string => 'Delete '.$r->name.'?')
            ->modalDescription('Its teams and its games not yet started are deleted. Games already played stay as ordinary matches, so careers and stats keep them. This can\'t be undone.')
            ->schema([Textarea::make('reason')->label('Reason')->required()->rows(2)->maxLength(255)])
            ->modalSubmitActionLabel('Delete')
            ->action(function (Tournament $record, array $data) {
                $summary = ['name' => $record->name, 'sport' => $record->sport, 'host' => $record->user_id, 'reason' => $data['reason']];
                [$deleted, $kept] = DB::transaction(function () use ($record): array {
                    $deleted = 0;
                    foreach (LiveMatch::where('tournament_id', $record->id)->whereRaw('lower(status) = ?', ['scheduled'])->get() as $m) {
                        $m->delete();
                        $deleted++;
                    }
                    $kept = LiveMatch::where('tournament_id', $record->id)->update([
                        'tournament_id' => null, 'tournament_home_team_id' => null, 'tournament_away_team_id' => null,
                    ]);
                    TournamentTeam::where('tournament_id', $record->id)->delete();
                    $record->delete();

                    return [$deleted, $kept];
                });
                AdminAction::log('tournament.deleted', $summary + ['games_deleted' => $deleted, 'games_kept' => $kept, 'tournament_id' => $record->id]);
                Notification::make()->success()->title('Deleted')->body($kept ? $kept.' played games kept as ordinary matches.' : null)->send();

                return redirect(TournamentResource::getUrl());
            });
    }
}
