<?php

declare(strict_types=1);

namespace App\Services;

use App\Models\LiveMatch;
use App\Models\MatchJoinRequest;
use App\Models\Notification;
use App\Models\User;
use App\Support\MediaUrl;
use Illuminate\Support\Collection;

/**
 * What became of the join request behind each "X wants to join A vs B" notice, so the bell
 * can offer Accept / Decline only while the request is really open and say how it ended
 * after that. The notice carries no request id, so it is paired by its sentence and the
 * moment it was written (both are created in the same call).
 */
final class JoinRequestNotices
{
    /** A match nobody started is given this long past its time before its requests lapse. */
    private const GRACE_HOURS = 24;

    /** With no scheduled time to go by, a request lapses this long after it was sent. */
    private const UNSCHEDULED_DAYS = 14;

    /**
     * @param  Collection<int, Notification>  $rows
     * @return array<int, array<string, mixed>> by notification id
     */
    public static function forInbox(User $owner, Collection $rows): array
    {
        $notices = $rows->filter(fn (Notification $n): bool => self::isRequest($n));
        if ($notices->isEmpty()) {
            return [];
        }

        $matches = LiveMatch::query()->where('user_id', $owner->id)
            ->whereIn('id', MatchJoinRequest::query()->select('match_id'))
            ->get()->keyBy('id');
        $bySentence = [];
        if ($matches->isNotEmpty()) {
            $requests = MatchJoinRequest::query()
                ->with('requester:id,name,player_id,avatar')
                ->whereIn('match_id', $matches->keys())
                ->orderByDesc('id')->limit(300)->get();
            foreach ($requests as $r) {
                $m = $matches->get($r->match_id);
                $bySentence[self::sentence((string) $r->requester?->name, $m)][] = $r;
            }
        }

        $out = [];
        foreach ($notices as $n) {
            $at = $n->created_at?->getTimestamp() ?? 0;
            $req = collect($bySentence[trim((string) $n->body)] ?? [])
                ->sortBy(fn (MatchJoinRequest $r): int => abs(($r->created_at?->getTimestamp() ?? 0) - $at))
                ->first();
            $out[(int) $n->id] = $req === null
                // The match or the player is gone: nothing left to answer.
                ? ['id' => null, 'state' => 'closed', 'team' => null, 'avatar' => null]
                : self::describe($req, $matches->get($req->match_id));
        }

        return $out;
    }

    /** pending | accepted | declined | cancelled | ended (match over) | closed (never played). */
    public static function state(MatchJoinRequest $req, LiveMatch $match): string
    {
        if ($req->status !== MatchJoinRequest::PENDING) {
            return (string) $req->status;
        }
        if ($match->scoringLocked()) {
            return 'ended';
        }
        if (strtolower(trim((string) $match->status)) !== 'scheduled') {
            return MatchJoinRequest::PENDING; // under way: a late player can still be let in
        }
        $lapses = $match->scheduled_at !== null
            ? $match->scheduled_at->copy()->addHours(self::GRACE_HOURS)
            : $req->created_at?->copy()->addDays(self::UNSCHEDULED_DAYS);

        return $lapses !== null && $lapses->isPast() ? 'closed' : MatchJoinRequest::PENDING;
    }

    /** @return array<string, mixed> */
    private static function describe(MatchJoinRequest $req, LiveMatch $match): array
    {
        $avatar = (string) ($req->requester?->avatar ?? '');

        return [
            'id' => (int) $req->id,
            'state' => self::state($req, $match),
            // Where an accepted player went.
            'team' => match ($req->side) {
                'home' => (string) $match->home,
                'away' => (string) $match->away,
                default => null,
            },
            'avatar' => $avatar !== '' ? MediaUrl::resolve($avatar) : null,
        ];
    }

    private static function isRequest(Notification $n): bool
    {
        // By its words, as the app reads it; a player's comment may use the same ones.
        return $n->audience_type === 'user'
            && ! in_array($n->source, \App\Services\Social\SocialNotifier::KINDS, true)
            && str_contains(mb_strtolower($n->title.' '.$n->body), 'wants to join');
    }

    /** The body MatchJoinController writes for this request. */
    private static function sentence(string $name, LiveMatch $m): string
    {
        return trim(($name ?: 'A player')." wants to join {$m->home} vs {$m->away}");
    }
}
