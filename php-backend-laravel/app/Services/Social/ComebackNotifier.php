<?php

declare(strict_types=1);

namespace App\Services\Social;

use App\Models\Notification;
use App\Models\User;
use App\Support\PlatformRules;
use Illuminate\Support\Carbon;
use Illuminate\Support\Facades\DB;

/**
 * "Your teammates played 2 matches this week. Join the next one!" — for a player who used to
 * play and hasn't for a while, when the people they played WITH are still at it.
 *
 * Runs once a week. Someone who never answers is asked three times and then left alone until
 * they play again; so is anyone whose last match is older than the look-back below.
 */
final class ComebackNotifier
{
    /** notifications.source, ≤ 12 characters. */
    public const KIND = 'comeback';

    /** Same-side players in this many days count as teammates; a longer gap is not chased. */
    private const TEAM_DAYS = 90;

    private const MAX_UNANSWERED = 3;

    /** @return list<array{user: User, matches: int, title: string, body: string}> who would be asked now */
    public function due(): array
    {
        if (! PlatformRules::bool('match_alerts.enabled') || ! PlatformRules::bool('match_alerts.comeback')) {
            return [];
        }

        // Every public finished match in the look-back: who was on which side.
        $rows = DB::table('player_match_stats as s')->join('live_matches as m', 'm.id', '=', 's.match_id')
            ->whereNotNull('s.player_id')->where('s.played', true)->whereNotNull('s.side')
            ->where('m.is_private', false)->whereNull('m.hidden_at')
            ->where('m.completed_at', '>=', now()->subDays(self::TEAM_DAYS)->toDateTimeString())
            ->get(['s.player_id', 's.side', 's.match_id', 'm.completed_at']);

        $weekAgo = now()->subDays(7);
        $sides = [];        // "match:side" => player ids
        $played = [];       // player => match id => true
        $last = [];         // player => last match time
        $thisWeek = [];     // match id => player ids
        foreach ($rows as $r) {
            $pid = (string) $r->player_id;
            $at = Carbon::parse($r->completed_at);
            $sides[$r->match_id.':'.$r->side][] = $pid;
            $played[$pid][$r->match_id.':'.$r->side] = true;
            $last[$pid] = isset($last[$pid]) && $last[$pid]->gt($at) ? $last[$pid] : $at;
            if ($at->gte($weekAgo)) {
                $thisWeek[(int) $r->match_id][] = $pid;
            }
        }
        if ($thisWeek === []) {
            return [];
        }

        $away = now()->subDays(PlatformRules::int('match_alerts.comeback_days'));
        $lapsed = array_keys(array_filter($last, static fn (Carbon $at): bool => $at->lte($away)));
        $users = User::query()->whereIn('player_id', array_map('strval', $lapsed))->where('is_guest', false)->orderBy('id')->get();

        $out = [];
        foreach ($users as $user) {
            $pid = (string) $user->player_id;
            $mates = [];
            foreach (array_keys($played[$pid]) as $side) {
                foreach ($sides[$side] as $mate) {
                    if ($mate !== $pid) {
                        $mates[$mate] = true;
                    }
                }
            }
            $matches = 0;
            $seen = []; // teammate => matches this week
            foreach ($thisWeek as $ids) {
                $there = array_filter(array_unique($ids), static fn (string $id): bool => isset($mates[$id]));
                if ($there !== []) {
                    $matches++;
                    foreach ($there as $id) {
                        $seen[$id] = ($seen[$id] ?? 0) + 1;
                    }
                }
            }
            if ($matches === 0 || ! $this->mayAsk($user, $last[$pid])) {
                continue;
            }
            arsort($seen);
            $names = $this->names($user, array_map('strval', array_keys($seen)));
            if ($names === '') {
                continue;
            }
            $out[] = [
                'user' => $user,
                'matches' => $matches,
                'title' => 'Your teammates played '.($matches === 1 ? 'a match' : "{$matches} matches").' this week',
                'body' => $names.' played. Join the next one!',
            ];
        }

        return $out;
    }

    /** @return int invites sent */
    public function send(): int
    {
        $due = $this->due();
        foreach ($due as $row) {
            Notification::query()->create([
                'title' => $row['title'],
                'body' => mb_substr($row['body'], 0, 300),
                'deep_link' => 'haraan://actionboard',
                'audience_type' => 'user',
                'audience_value' => (string) $row['user']->id,
                'status' => 'sent',
                'source' => self::KIND,
            ]);
        }

        return count($due);
    }

    private function mayAsk(User $user, Carbon $lastPlayed): bool
    {
        $asked = Notification::query()->where('audience_type', 'user')->where('audience_value', (string) $user->id)
            ->where('source', self::KIND)->where('created_at', '>', $lastPlayed)->pluck('created_at');

        return $asked->count() < self::MAX_UNANSWERED
            && ! $asked->contains(fn ($at): bool => Carbon::parse($at)->gt(now()->subDays(6)));
    }

    /**
     * "Ravi", "Ravi and Sai", "Ravi, Sai and 3 others" — the ones who played most first.
     *
     * @param  list<string>  $playerIds
     */
    private function names(User $user, array $playerIds): string
    {
        $found = User::query()->whereIn('player_id', $playerIds)->where('is_guest', false)->get()->keyBy('player_id');
        $names = [];
        foreach ($playerIds as $id) {
            $mate = $found->get($id);
            $name = trim((string) $mate?->name);
            if ($name !== '' && ! User::blockExistsBetween($user, $mate)) {
                $names[] = mb_substr($name, 0, 40);
            }
        }
        $more = count($names) - 2;

        return match (true) {
            $names === [] => '',
            $more === -1 => $names[0],
            $more === 0 => $names[0].' and '.$names[1],
            default => "{$names[0]}, {$names[1]} and {$more} ".($more === 1 ? 'other' : 'others'),
        };
    }
}
