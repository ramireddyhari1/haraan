<?php

declare(strict_types=1);

namespace App\Support\Rewards;

use App\Services\Rewards\BadgeService;

/**
 * What a badge can measure. Each metric is computed from real data by
 * {@see BadgeService::metrics()} — nothing here is invented.
 *
 * Career metrics (runs, goals, points won…) are read from the player's career IN ONE SPORT
 * (player_sport_careers): the badge's own `sport`, or the metric's natural sport when the
 * badge names none (runs → cricket, goals → football).
 */
final class BadgeMetrics
{
    public const METRICS = [
        'matches_played' => 'Verified matches played (XP ledger, all sports)',
        'wins' => 'Verified wins (all sports)',
        'player_of_match' => 'Player of the match awards',
        'best_win_streak' => 'Best run of consecutive wins',
        'high_score' => 'Highest cricket score',
        'career_wickets' => 'Career wickets (cricket)',
        'district_rank' => 'District rank at or better than',
        'play_streak_weeks' => 'Best weekly play streak',
        // Career in the badge's sport.
        'sport_matches' => 'Matches played in the badge’s sport',
        'sport_wins' => 'Wins in the badge’s sport',
        'runs' => 'Career runs (cricket)',
        'wickets' => 'Career wickets, from the scorebook (cricket)',
        'sixes' => 'Career sixes (cricket)',
        'fifties' => 'Innings of 50+ (cricket)',
        'hundreds' => 'Innings of 100+ (cricket)',
        'catches' => 'Catches (cricket)',
        'goals' => 'Goals (football)',
        'assists' => 'Assists (football)',
        'points' => 'Points scored (basketball / kabaddi)',
        'raid_points' => 'Raid points (kabaddi)',
        'tackle_points' => 'Tackle points (kabaddi)',
        'points_won' => 'Points won (badminton, table tennis, volleyball, tennis)',
        'aces' => 'Aces (tennis, badminton, table tennis, volleyball)',
        // Cricket feats: how many times the player did it IN ONE MATCH (innings / spell).
        'feat_fifty' => 'Innings of 50+ (cricket)',
        'feat_century' => 'Innings of 100+ (cricket)',
        'feat_quickfire' => 'Innings of 30+ at a strike rate of 200+ (cricket)',
        'feat_six_machine' => 'Innings with 5+ sixes (cricket)',
        'feat_boundary_rush' => 'Overs with 4+ boundaries off the player’s bat (cricket)',
        'feat_hattrick' => 'Hat-tricks: wickets on 3 of the bowler’s balls in a row (cricket)',
        'feat_three_for' => 'Spells of 3+ wickets (cricket)',
        'feat_five_for' => 'Spells of 5+ wickets (cricket)',
        'feat_maiden' => 'Maiden overs (cricket)',
        'feat_tight_spell' => 'Spells of 2+ overs at 4 an over or less (cricket)',
        'feat_safe_hands' => 'Matches with 3+ catches (cricket)',
        'feat_all_rounder' => 'Matches with 25+ runs and 2+ wickets (cricket)',
        'feat_finisher' => 'Winning runs hit in a chase (cricket)',
    ];

    /**
     * The order a badge's tier ranks in — the profile showcase puts the rarest first.
     */
    public const TIER_RANK = ['bronze' => 1, 'silver' => 2, 'gold' => 3, 'platinum' => 4, 'legend' => 5];

    /**
     * The ladder title on the profile's Badges tab — short, in the player's words.
     */
    public const LADDER_TITLES = [
        'matches_played' => 'Matches', 'wins' => 'Wins', 'player_of_match' => 'Player of the match',
        'best_win_streak' => 'Win streak', 'high_score' => 'Highest score', 'career_wickets' => 'Wickets',
        'district_rank' => 'District rank', 'play_streak_weeks' => 'Weekly streak',
        'sport_matches' => 'Matches', 'sport_wins' => 'Wins', 'runs' => 'Runs', 'wickets' => 'Wickets', 'sixes' => 'Sixes',
        'fifties' => 'Fifties', 'hundreds' => 'Hundreds', 'catches' => 'Catches', 'goals' => 'Goals',
        'assists' => 'Assists', 'points' => 'Points', 'raid_points' => 'Raid points',
        'tackle_points' => 'Tackle points', 'points_won' => 'Points won', 'aces' => 'Aces',
        'feat_fifty' => 'Half-Century', 'feat_century' => 'Century', 'feat_quickfire' => 'Quickfire',
        'feat_six_machine' => 'Six Machine', 'feat_boundary_rush' => 'Boundary Rush', 'feat_hattrick' => 'Hat-trick',
        'feat_three_for' => 'Three-for', 'feat_five_for' => 'Five-for', 'feat_maiden' => 'Maiden Master',
        'feat_tight_spell' => 'Tight Spell', 'feat_safe_hands' => 'Safe Hands', 'feat_all_rounder' => 'All-rounder',
        'feat_finisher' => 'Finisher',
    ];

    /** Metrics read from player_sport_careers, and the sport a badge without one means. */
    public const SPORT_METRICS = [
        'sport_matches' => null, 'sport_wins' => null,
        'runs' => 'cricket', 'wickets' => 'cricket', 'sixes' => 'cricket', 'fifties' => 'cricket', 'hundreds' => 'cricket', 'catches' => 'cricket',
        'goals' => 'football', 'assists' => 'football',
        'points' => 'basketball', 'raid_points' => 'kabaddi', 'tackle_points' => 'kabaddi',
        'points_won' => 'badminton', 'aces' => 'tennis',
        'feat_fifty' => 'cricket', 'feat_century' => 'cricket', 'feat_quickfire' => 'cricket', 'feat_six_machine' => 'cricket',
        'feat_boundary_rush' => 'cricket', 'feat_hattrick' => 'cricket', 'feat_three_for' => 'cricket', 'feat_five_for' => 'cricket',
        'feat_maiden' => 'cricket', 'feat_tight_spell' => 'cricket', 'feat_safe_hands' => 'cricket', 'feat_all_rounder' => 'cricket',
        'feat_finisher' => 'cricket',
    ];

    public static function isFeat(string $metric): bool
    {
        return str_starts_with($metric, 'feat_');
    }

    public static function exists(string $metric): bool
    {
        return array_key_exists($metric, self::METRICS);
    }

    public static function isSportMetric(string $metric): bool
    {
        return array_key_exists($metric, self::SPORT_METRICS);
    }

    /** The sport a badge measures in: its own, else the metric's natural one (null = any). */
    public static function sportFor(string $metric, ?string $badgeSport): ?string
    {
        $badgeSport = $badgeSport !== null && $badgeSport !== '' ? $badgeSport : null;

        return $badgeSport ?? (self::SPORT_METRICS[$metric] ?? null);
    }

    /** Lower is better for ranks; everything else unlocks at or above the threshold. */
    public static function reached(string $metric, ?int $value, int $threshold): bool
    {
        if ($metric === 'district_rank') {
            return $value !== null && $value > 0 && $value <= $threshold;
        }

        return (int) $value >= $threshold;
    }
}
