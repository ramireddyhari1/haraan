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
    ];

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
    ];

    /** Metrics read from player_sport_careers, and the sport a badge without one means. */
    public const SPORT_METRICS = [
        'sport_matches' => null, 'sport_wins' => null,
        'runs' => 'cricket', 'wickets' => 'cricket', 'sixes' => 'cricket', 'fifties' => 'cricket', 'hundreds' => 'cricket', 'catches' => 'cricket',
        'goals' => 'football', 'assists' => 'football',
        'points' => 'basketball', 'raid_points' => 'kabaddi', 'tackle_points' => 'kabaddi',
        'points_won' => 'badminton', 'aces' => 'tennis',
    ];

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
