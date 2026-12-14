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
 * earned it, so the app can say why — a label nobody can check is decoration. No tag shows
 * until the player has player_profile.tags_min_matches matches (50) in that sport.
 */
final class PlayerCareerPath
{
    public function __construct(private readonly BadgeService $badges) {}

    /**
     * @return array{tags: list<array<string, mixed>>, next: list<array<string, mixed>>, locked: array<string, mixed>|null}|null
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
        $locked = null;
        if (PlatformRules::bool('player_profile.tags_enabled')) {
            // A style tag is a verdict on a career, so it waits for one: no tags in a sport
            // until the player has this many matches in it. Before that the profile shows how
            // far off the unlock is (main sport first), never a guess from a handful of games.
            $gate = max(1, PlatformRules::int('player_profile.tags_min_matches'));
            // Main sport first, then the others by matches played.
            $ordered = $careers->sortByDesc(fn (PlayerSportCareer $c) => [$c->sport === $main ? 1 : 0, (int) $c->matches]);
            foreach ($ordered as $c) {
                if ((int) $c->matches < $gate) {
                    $locked ??= ['sport' => (string) $c->sport, 'matches' => (int) $c->matches, 'needed' => $gate];
                    continue;
                }
                array_push($tags, ...$this->tagsFor((string) $c->sport, $c));
            }
            if ($tags !== []) {
                $locked = null;
            } elseif ($locked === null) {
                $locked = ['sport' => $main ?? 'cricket', 'matches' => 0, 'needed' => $gate];
            }
            $tags = array_slice($tags, 0, max(1, PlatformRules::int('player_profile.tags_max')));
        }

        return [
            'tags' => $tags,
            'locked' => $locked,
            'next' => $this->badges->upcoming($user, max(1, PlatformRules::int('player_profile.next_goals'))),
        ];
    }

    /**
     * The tags one sport's career earns, best first: the profile header shows only the first
     * two, so a player's identity (All-rounder, then their best batting and bowling tag) leads.
     *
     * @return list<array{key: string, label: string, sport: string, kind: string, why: string}>
     */
    private function tagsFor(string $sport, PlayerSportCareer $c): array
    {
        $t = (array) $c->totals;
        $n = fn (string $k): int => (int) ($t[$k] ?? 0);
        $int = fn (string $k): int => PlatformRules::int('player_profile.'.$k);
        $matches = (int) $c->matches;
        $out = [];
        $add = function (string $kind, string $key, string $label, string $why) use (&$out, $sport): void {
            $out[] = ['key' => $key, 'label' => $label, 'sport' => $sport, 'kind' => $kind, 'why' => $why];
        };

        if ($sport === 'cricket') {
            $runs = $n('runs');
            $balls = $n('balls_faced');
            $outs = $n('outs');
            $innings = $n('batting_innings');
            $sr = $balls > 0 ? $runs * 100 / $balls : 0.0;
            $avg = $outs > 0 ? $runs / $outs : (float) $runs;
            $wkts = $n('wickets');
            $bowled = $n('balls_bowled');
            $econ = $bowled > 0 ? $n('runs_conceded') * 6 / $bowled : 99.0;

            // ── All-round: both disciplines, so it leads.
            if ($runs >= $int('tag_all_rounder_runs') && $wkts >= $int('tag_all_rounder_wickets')) {
                $add('all', 'all_rounder', 'All-rounder', $runs.' runs and '.$wkts.' wickets');
            }

            // ── Batting: runs and strike rate. The first earned is the one shown.
            $bat = [];
            if ($balls >= $int('tag_hard_hitter_min_balls') && $sr >= $int('tag_hard_hitter_strike_rate')) {
                $bat[] = ['hard_hitter', 'Hard hitter', 'Strike rate '.number_format($sr, 1).' over '.$balls.' balls'];
            }
            if ($runs >= $int('tag_run_machine_runs') && $avg >= $int('tag_run_machine_average')) {
                $bat[] = ['run_machine', 'Run machine', number_format($runs).' runs at an average of '.number_format($avg, 1)];
            }
            if ($innings >= $int('tag_anchor_min_innings') && $outs > 0 && $avg >= $int('tag_anchor_average')
                && $sr < $int('tag_hard_hitter_strike_rate')) {
                $bat[] = ['anchor', 'Anchor', 'Average '.number_format($avg, 1).' in '.$innings.' innings'];
            }
            $sixes = $n('sixes');
            if ($sixes >= $int('tag_six_hitter_sixes') && $sixes > 0 && $balls / $sixes <= $int('tag_six_hitter_balls_per_six')) {
                $bat[] = ['six_hitter', 'Six hitter', $sixes.' sixes, one every '.number_format($balls / $sixes, 1).' balls'];
            }
            $boundaryRuns = $n('fours') * 4 + $sixes * 6;
            if ($runs >= $int('tag_boundary_hunter_min_runs') && $runs > 0
                && $boundaryRuns * 100 / $runs >= $int('tag_boundary_hunter_percent')) {
                $bat[] = ['boundary_hunter', 'Boundary hunter', round($boundaryRuns * 100 / $runs).'% of '.number_format($runs).' runs in fours and sixes'];
            }
            if ($n('feat_finisher') >= $int('tag_finisher_chases')) {
                $bat[] = ['finisher', 'Finisher', 'Hit the winning runs in '.$n('feat_finisher').' chases'];
            }

            // ── Bowling: wickets and economy.
            $bowl = [];
            if ($wkts >= $int('tag_wicket_taker_wickets')) {
                $bowl[] = ['wicket_taker', 'Wicket taker', $wkts.' wickets in '.$matches.' matches'];
            }
            if ($wkts >= $int('tag_strike_bowler_min_wickets') && $wkts > 0
                && $bowled / $wkts <= $int('tag_strike_bowler_balls_per_wicket')) {
                $bowl[] = ['strike_bowler', 'Strike bowler', 'A wicket every '.number_format($bowled / $wkts, 1).' balls'];
            }
            if ($bowled >= $int('tag_economy_min_balls') && $econ <= PlatformRules::float('player_profile.tag_economy_max')) {
                $bowl[] = ['economical', 'Economical', 'Economy '.number_format($econ, 2).' over '.intdiv($bowled, 6).' overs'];
            }
            if ($bowled >= $int('tag_economy_min_balls') && $bowled > 0
                && $n('dots_bowled') * 100 / $bowled >= $int('tag_dot_ball_percent')) {
                $bowl[] = ['dot_ball_bowler', 'Dot-ball bowler', round($n('dots_bowled') * 100 / $bowled).'% dot balls'];
            }

            // ── Fielding.
            $field = [];
            $catches = $n('catches');
            $runOuts = $n('run_outs');
            $stumpings = $n('stumpings');
            $dismissals = $catches + $runOuts + $stumpings;
            if ($stumpings >= $int('tag_keeper_stumpings')) {
                $field[] = ['sharp_keeper', 'Sharp keeper', $stumpings.' stumpings and '.$catches.' catches'];
            }
            if ($catches >= $int('tag_safe_hands_catches')) {
                $field[] = ['safe_hands', 'Safe hands', $catches.' catches'];
            }
            if ($runOuts >= $int('tag_rocket_arm_run_outs')) {
                $field[] = ['rocket_arm', 'Rocket arm', $runOuts.' run-outs'];
            }
            if ($matches > 0 && $dismissals * 100 / $matches >= $int('tag_gun_fielder_per_100')) {
                $field[] = ['gun_fielder', 'Gun fielder', $dismissals.' dismissals in '.$matches.' matches'];
            }

            // Best of each discipline first, then the rest in the same order.
            $lists = ['bat' => $bat, 'bowl' => $bowl, 'field' => $field];
            foreach ($lists as $kind => $list) {
                if ($list !== []) {
                    $add($kind, ...$list[0]);
                }
            }
            foreach ($lists as $kind => $list) {
                foreach (array_slice($list, 1) as $row) {
                    $add($kind, ...$row);
                }
            }
        } elseif ($sport === 'football') {
            $goals = $n('goals');
            if ($goals >= $int('tag_goal_scorer_goals') && $matches > 0) {
                $add('attack', 'goal_scorer', 'Goal scorer', $goals.' goals in '.$matches.' matches');
            }
            if ($n('assists') >= $int('tag_playmaker_assists')) {
                $add('attack', 'playmaker', 'Playmaker', $n('assists').' assists');
            }
        } elseif ($sport === 'basketball') {
            if ($matches > 0 && $n('points') / $matches >= $int('tag_scorer_points_per_match')) {
                $add('attack', 'scorer', 'Scorer', number_format($n('points') / $matches, 1).' points a match');
            }
        } elseif ($sport === 'kabaddi') {
            if ($n('raid_points') >= $int('tag_raider_points')) {
                $add('attack', 'raider', 'Raider', $n('raid_points').' raid points');
            }
            if ($n('tackle_points') >= $int('tag_defender_points')) {
                $add('defence', 'defender', 'Defender', $n('tackle_points').' tackle points');
            }
        } elseif ($n('aces') >= $int('tag_ace_server_aces')) {
            $add('attack', 'ace_server', 'Ace server', $n('aces').' aces');
        }

        // Any sport.
        if ($matches >= $int('tag_winner_min_matches') && $matches > 0
            && (int) $c->wins * 100 / $matches >= $int('tag_winner_win_percent')) {
            $add('any', 'winner', 'Winner', round((int) $c->wins * 100 / $matches).'% wins in '.$matches.' matches');
        }
        if ($matches >= $int('tag_regular_matches')) {
            $add('any', 'regular', 'Regular', $matches.' matches');
        }

        return $out;
    }
}
