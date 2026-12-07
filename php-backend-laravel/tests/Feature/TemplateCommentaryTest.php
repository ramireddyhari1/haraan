<?php

declare(strict_types=1);

namespace Tests\Feature;

use App\Models\AppSetting;
use App\Services\TemplateCommentary;
use App\Support\PlatformRules;
use Illuminate\Foundation\Testing\RefreshDatabase;
use Tests\TestCase;

class TemplateCommentaryTest extends TestCase
{
    use RefreshDatabase;

    public function test_a_six_reads_as_a_sentence_with_the_names_filled_in(): void
    {
        $line = TemplateCommentary::line([
            'type' => 'runs', 'runs' => 6, 'batter' => 'V Rambabu',
            'bowler' => 'Venkata Krishna', 'team' => 'Vontimitta', 'seed' => 1,
        ]);

        $this->assertNotNull($line);
        $this->assertStringContainsString('V Rambabu', $line);
        $this->assertStringNotContainsString('{', $line);
    }

    public function test_the_same_ball_always_gets_the_same_line(): void
    {
        $facts = ['type' => 'runs', 'runs' => 4, 'batter' => 'Siva', 'bowler' => 'Kumar', 'team' => 'Kadapa', 'seed' => 42];

        $this->assertSame(TemplateCommentary::line($facts), TemplateCommentary::line($facts));
    }

    public function test_a_catch_with_no_fielder_recorded_never_leaves_a_blank(): void
    {
        foreach (range(1, 30) as $seed) {
            $line = TemplateCommentary::line([
                'type' => 'wicket', 'how' => 'caught', 'batter' => 'Siva',
                'bowler' => 'Kumar', 'fielder' => '', 'team' => 'Kadapa', 'seed' => $seed,
            ]);
            $this->assertNotNull($line);
            $this->assertStringNotContainsString('{fielder}', $line);
            $this->assertStringNotContainsString('  ', $line);
        }
    }

    public function test_recent_lines_are_not_repeated(): void
    {
        $facts = ['type' => 'runs', 'runs' => 4, 'batter' => 'Siva', 'bowler' => 'Kumar', 'team' => 'Kadapa', 'seed' => 7];
        $first = TemplateCommentary::line($facts);

        $this->assertNotSame($first, TemplateCommentary::line($facts, [$first]));
    }

    public function test_control_lines_replace_the_built_in_ones(): void
    {
        AppSetting::set(PlatformRules::storageKey('text_commentary.six'), '{batter} sends {bowler} into orbit for {team}!', PlatformRules::GROUP);

        $this->assertSame('Siva sends Kumar into orbit for Kadapa!', TemplateCommentary::line([
            'type' => 'runs', 'runs' => 6, 'batter' => 'Siva', 'bowler' => 'Kumar', 'team' => 'Kadapa', 'seed' => 3,
        ]));
    }

    public function test_modes_decide_between_ai_phrase_bank_and_shorthand(): void
    {
        $facts = ['type' => 'runs', 'runs' => 6, 'batter' => 'Siva', 'bowler' => 'Kumar', 'team' => 'Kadapa', 'seed' => 3];

        // Default: AI line when there is one, otherwise the phrase bank.
        $this->assertSame('AI line', TemplateCommentary::choose('AI line', 'Kumar to Siva, SIX', $facts));
        $this->assertNotSame('Kumar to Siva, SIX', TemplateCommentary::choose('', 'Kumar to Siva, SIX', $facts));

        AppSetting::set(PlatformRules::storageKey('text_commentary.mode'), TemplateCommentary::MODE_PHRASES, PlatformRules::GROUP);
        $this->assertFalse(TemplateCommentary::aiAllowed());
        $this->assertNotSame('AI line', TemplateCommentary::choose('AI line', 'Kumar to Siva, SIX', $facts));

        AppSetting::set(PlatformRules::storageKey('text_commentary.mode'), TemplateCommentary::MODE_AI_ONLY, PlatformRules::GROUP);
        $this->assertSame('Kumar to Siva, SIX', TemplateCommentary::choose('', 'Kumar to Siva, SIX', $facts));
    }
}
