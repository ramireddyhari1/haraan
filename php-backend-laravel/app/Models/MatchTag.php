<?php

declare(strict_types=1);

namespace App\Models;

use App\Models\Concerns\AuditsAdminChanges;
use Illuminate\Database\Eloquent\Model;

/**
 * A one-match tag ("Thirty Club!", "Net Ripper!") edited in /control → Rewards → Match tags.
 * Worked out from a finished match's scorecard by {@see \App\Services\Stats\MatchTags}.
 *
 * @property array<int, array{metric: string, op: string, value: int|float}> $rules
 */
final class MatchTag extends Model
{
    use AuditsAdminChanges;

    public const GROUNDS = ['normal' => 'Normal grounds', 'box' => 'Box cricket', 'any' => 'Every ground'];

    /** What a rule can look at: one player's figures in the match. */
    public const METRICS = [
        'runs' => 'Runs scored', 'balls' => 'Balls faced', 'fours' => 'Fours', 'sixes' => 'Sixes',
        'boundaries' => 'Fours + sixes', 'strike_rate' => 'Strike rate', 'not_out' => 'Not out (1 = yes)',
        'wickets' => 'Wickets', 'balls_bowled' => 'Balls bowled', 'runs_conceded' => 'Runs conceded',
        'economy' => 'Economy (runs an over)', 'maidens' => 'Maiden overs',
        'catches' => 'Catches', 'stumpings' => 'Stumpings', 'run_outs' => 'Run-outs',
        'dismissals' => 'Catches + stumpings + run-outs',
    ];

    /** The medal art the app has for a tag (the same art as the feat badges). */
    public const ICONS = [
        'feat_bat' => 'Bat', 'feat_ball' => 'Ball', 'feat_stumps' => 'Stumps', 'feat_launch' => 'Six (launch)',
        'feat_target' => 'Target', 'feat_bolt' => 'Lightning', 'feat_flame' => 'Flame', 'feat_crown' => 'Crown',
        'feat_clock' => 'Clock', 'feat_gloves' => 'Gloves', 'feat_star' => 'Star', 'feat_trophy' => 'Trophy',
    ];

    protected $fillable = ['key', 'ground', 'name', 'description', 'icon', 'tier', 'rules', 'is_active', 'sort'];

    protected $casts = [
        'rules' => 'array',
        'is_active' => 'boolean',
        'sort' => 'integer',
    ];
}
