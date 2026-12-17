<?php

declare(strict_types=1);

namespace App\Services;

use App\Events\MatchUpdated;
use App\Models\LiveMatch;
use App\Models\MatchJoinRequest;
use App\Models\Notification;
use Illuminate\Support\Facades\DB;

/**
 * Accept or decline a "let me play" request on a match. The creator does it from the
 * app; Haraan can do it from /control → Matches. One code path, so both slot the
 * player the same way and send the same notice.
 */
final class MatchJoinDecision
{
    public static function decline(MatchJoinRequest $req, LiveMatch $match): void
    {
        $req->update(['status' => MatchJoinRequest::DECLINED, 'responded_at' => now()]);
        self::notify(
            (int) $req->requester_id,
            'Join request update',
            "Your request to join {$match->home} vs {$match->away} wasn't accepted this time.",
        );
    }

    /** Slots the player into a squad (the smaller side unless one is given) and uses a slot. */
    public static function accept(MatchJoinRequest $req, LiveMatch $match, ?string $side = null): void
    {
        DB::transaction(function () use ($req, $match, $side): void {
            $home = is_array($match->home_squad) ? $match->home_squad : [];
            $away = is_array($match->away_squad) ? $match->away_squad : [];
            // Default to the side with fewer players so teams stay balanced.
            $side ??= count($home) <= count($away) ? 'home' : 'away';

            $u = $req->requester;
            $entry = ['id' => $u->player_id ?: (string) $u->id, 'name' => $u->name ?: 'Player'];
            if ($side === 'home') {
                $home[] = $entry;
                $match->home_squad = $home;
            } else {
                $away[] = $entry;
                $match->away_squad = $away;
            }
            $match->slots_needed = max(0, (int) $match->slots_needed - 1);
            if ($match->slots_needed === 0) {
                $match->open_to_join = false; // full — stop showing it in discovery
            }
            $match->save();

            $req->update([
                'status' => MatchJoinRequest::ACCEPTED,
                'side' => $side,
                'responded_at' => now(),
            ]);
        });

        MatchUpdated::dispatch($match->id);
        self::notify(
            (int) $req->requester_id,
            "You're in! 🎉",
            "Your request to join {$match->home} vs {$match->away} was accepted.",
        );
    }

    private static function notify(int $userId, string $title, string $body): void
    {
        if ($userId <= 0) {
            return;
        }
        try {
            Notification::create([
                'title' => $title,
                'body' => $body,
                'audience_type' => 'user',
                'audience_value' => (string) $userId,
                'status' => 'sent',
                'deep_link' => 'haraan://matches/scheduled',
            ]);
        } catch (\Throwable $e) {
            // best-effort — the decision already stands.
        }
    }
}
