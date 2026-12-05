<?php

declare(strict_types=1);

namespace App\Services\Stats;

use App\Models\PlayerSportCareer;
use App\Models\User;
use App\Services\Rewards\BadgeService;
use App\Support\PlatformRules;
use App\Support\SportRules;

/**
 * The "career path" card at the top of a profile: what kind of player the figures say this
 * person is (earned tags), and the next milestones on their road.
 *
 * Every tag is a rule over the player's real career in one sport (player_sport_careers), with
 * its thresholds in /control → Platform rules → Player profile. A tag carries the figures that
 * earned it, so the app can say why — a label nobody can check is decoration.
 */
final class PlayerCareerPath
{
    public function __construct(private readonly BadgeService $badges) {}

    /**
     * @return array{tags: list<array<string, mixed>>, next: list<array<string, mixed>>}|null
     */
    public function forUser(User $user): ?array
    {
        if (! PlatformRules::bool('player_profile.career_path_enabled')) {
            return null;
        }

        $pid = (string) $user->player_id;
        $careers = $pid === '' ? collect() : PlayerSportCareer::query()->where('player_id', $pid)->get()->keyBy('sport');
        $main = filled($user->primary_sport) ? SportRules::normalise((string) $user->primary_sport) : null;

        $tags = [];
        if (PlatformRules::bool('player_profile.tags_enabled')) {
            // Main sport first, then the others by matches played.
            $ordered = $careers->sortByDesc(fn (PlayerSportCareer $c) => [$c->sport === $main ? 1 : 0, (int) $c->matches]);
            foreach ($ordered as $c) {
                array_push($tags, ...$this->tagsFor((string) $c->sport, $c));
            }
            $tags = array_slice($tags, 0, max(1, PlatformRules::int('player_profile.tags_max')));
        }

        return [
            'tags' => $tags,
            'next' => $this->badges->upcoming($user, max(1, PlatformRules::int('player_profile.next_goals'))),
        ];
    }

    /** @return list<array{key: string, label: string, sport: string, why: string}> */
    private function tagsFor(string $sport, PlayerSportCareer $c): array
    {
        $t = (array) $c->totals;
        $n = fn (string $k): int => (int) ($t[$k] ?? 0);
        $matches = (int) $c->matches;
        $out = [];
        $add = function (string $key, string $label, string $why) use (&$out, $sport): void {
            $out[] = ['key' => $key, 'label' => $label, 'sport' => $sport, 'why' => $why];
        };

        if ($sport === 'cricket') {
            $balls = $n('balls_faced');
            $runs = $n('runs');
            if ($balls >= PlatformRules::int('player_profile.tag_hard_hitter_min_balls') && $balls > 0) {
                $sr = $runs * 100 / $balls;
                if ($sr >= PlatformRules::int('player_profile.tag_hard_hitter_strike_rate')) {
                    $add('hard_hitter', 'Hard hitter', 'Strike rate '.number_format($sr, 1).' over '.$balls.' balls');
                }
            }
            if ($n('sixes') >= PlatformRules::int('player_profile.tag_six_hitter_sixes')) {
                $add('six_hitter', 'Six hitter', $n('sixes').' sixes');
            }
            $outs = $n('outs');
            if ($n('batting_innings') >= PlatformRules::int('player_profile.tag_anchor_min_innings') && $outs > 0
                && $runs / $outs >= PlatformRules::int('player_profile.tag_anchor_average')) {
                $add('anchor', 'Anchor', 'Average '.number_format($runs / $outs, 1).' in '.$n('batting_innings').' innings');
            }
            $wkts = $n('wickets');
            $bowled = $n('balls_bowled');
            if ($wkts >= PlatformRules::int('player_profile.tag_strike_bowler_min_wickets') && $wkts > 0
                && $bowled / $wkts <= PlatformRules::int('player_profile.tag_strike_bowler_balls_per_wicket')) {
                $add('strike_bowler', 'Strike bowler', 'A wicket every '.number_format($bowled / $wkts, 1).' balls');
            }
            if ($bowled >= PlatformRules::int('player_profile.tag_economy_min_balls') && $bowled > 0) {
                $econ = $n('runs_conceded') * 6 / $bowled;
                if ($econ <= PlatformRules::float('player_profile.tag_economy_max')) {
                    $add('economical', 'Economical', 'Economy '.number_format($econ, 2).' over '.intdiv($bowled, 6).' overs');
                }
            }
            $catches = $n('catches');
            if ($catches >= PlatformRules::int('player_profile.tag_safe_hands_catches')) {
                $add('safe_hands', 'Safe hands', $catches.' catches');
            }
            if ($runs >= PlatformRules::int('player_profile.tag_all_rounder_runs') && $wkts >= PlatformRules::int('player_profile.tag_all_rounder_wickets')) {
                $add('all_rounder', 'All-rounder', $runs.' runs and '.$wkts.' wickets');
            }
        } elseif ($sport === 'football') {
            $goals = $n('goals');
            if ($goals >= PlatformRules::int('player_profile.tag_goal_scorer_goals') && $matches > 0) {
                $add('goal_scorer', 'Goal scorer', $goals.' goals in '.$matches.' matches');
            }
            if ($n('assists') >= PlatformRules::int('player_profile.tag_playmaker_assists')) {
                $add('playmaker', 'Playmaker', $n('assists').' assists');
            }
        } elseif ($sport === 'basketball') {
            if ($matches >= 5 && $n('points') / $matches >= PlatformRules::int('player_profile.tag_scorer_points_per_match')) {
                $add('scorer', 'Scorer', number_format($n('points') / $matches, 1).' points a match');
            }
        } elseif ($sport === 'kabaddi') {
            if ($n('raid_points') >= PlatformRules::int('player_profile.tag_raider_points')) {
                $add('raider', 'Raider', $n('raid_points').' raid points');
            }
            if ($n('tackle_points') >= PlatformRules::int('player_profile.tag_defender_points')) {
                $add('defender', 'Defender', $n('tackle_points').' tackle points');
            }
        } elseif ($n('aces') >= PlatformRules::int('player_profile.tag_ace_server_aces')) {
            $add('ace_server', 'Ace server', $n('aces').' aces');
        }

        // Any sport.
        if ($matches >= PlatformRules::int('player_profile.tag_winner_min_matches') && $matches > 0
            && (int) $c->wins * 100 / $matches >= PlatformRules::int('player_profile.tag_winner_win_percent')) {
            $add('winner', 'Winner', round((int) $c->wins * 100 / $matches).'% wins in '.$matches.' matches');
        }
        if ($matches >= PlatformRules::int('player_profile.tag_regular_matches')) {
            $add('regular', 'Regular', $matches.' matches');
        } elseif ($matches > 0 && $c->created_at !== null
            && $c->created_at->greaterThan(now()->subDays(PlatformRules::int('player_profile.tag_rising_days')))) {
            $add('rising', 'Rising', 'First match '.$c->created_at->diffForHumans());
        }

        return $out;
    }
}
