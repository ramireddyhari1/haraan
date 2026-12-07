<?php

declare(strict_types=1);

namespace Tests\Feature;

use App\Http\Controllers\Api\LiveMatchController;
use App\Models\AppSetting;
use App\Models\LiveMatch;
use App\Models\User;
use App\Services\TemplateCommentary;
use App\Support\PlatformRules;
use Illuminate\Foundation\Testing\RefreshDatabase;
use Illuminate\Support\Facades\DB;
use Illuminate\Support\Facades\Hash;
use Tests\TestCase;

/**
 * Ball-by-ball commentary from the phrase bank — every kind of ball and dismissal, run
 * through the REAL feed the app reads, not just the line writer in isolation.
 */
class TemplateCommentaryTest extends TestCase
{
    use RefreshDatabase;

    private const SQUAD_HOME = [
        ['id' => 'A1', 'name' => 'Asha'], ['id' => 'A2', 'name' => 'Arun'], ['id' => 'A3', 'name' => 'Anil'],
        ['id' => 'A4', 'name' => 'Ajay'], ['id' => 'A5', 'name' => 'Amar'], ['id' => 'A6', 'name' => 'Aditi'],
        ['id' => 'A7', 'name' => 'Akhil'], ['id' => 'A8', 'name' => 'Abhi'], ['id' => 'A9', 'name' => 'Arjun'],
        ['id' => 'A10', 'name' => 'Ashok'], ['id' => 'A11', 'name' => 'Avinash'], ['id' => 'A12', 'name' => 'Ayaan'],
        ['id' => 'A13', 'name' => 'Aravind'], ['id' => 'A14', 'name' => 'Ankit'], ['id' => 'A15', 'name' => 'Anand'],
    ];

    private const SQUAD_AWAY = [
        ['id' => 'B1', 'name' => 'Bala'], ['id' => 'B2', 'name' => 'Bhanu'], ['id' => 'B3', 'name' => 'Bindu'],
    ];

    // ── Every outcome through the real feed ────────────────────────────────────

    public function test_every_kind_of_ball_and_dismissal_reads_from_the_right_list_with_the_right_names(): void
    {
        $next = 3; // next incoming batter A3, A4, ...
        $in = function () use (&$next): string {
            return 'A'.($next++);
        };

        // [action type, payload, expected bank, fielder name or '']
        $balls = [
            ['runs', ['value' => 0], 'dot', ''],
            ['runs', ['value' => 1], 'single', ''],
            ['runs', ['value' => 2], 'runs', ''],
            ['runs', ['value' => 3], 'runs', ''],
            ['runs', ['value' => 4], 'four', ''],
            ['runs', ['value' => 5], 'runs', ''],
            ['runs', ['value' => 6], 'six', ''],
            ['wide', ['value' => 1], 'wide', ''],
            ['wide', ['value' => 3], 'wide', ''],
            ['noball', ['runs_off_bat' => 0], 'noball', ''],
            ['noball', ['runs_off_bat' => 4], 'noball_runs', ''],
            ['noball', ['runs_off_bat' => 6], 'noball_runs', ''],
            ['bye', ['value' => 2], 'byes', ''],
            ['legbye', ['value' => 1], 'legbyes', ''],
            ['wicket', ['dismissal' => 'bowled', 'new_batsman_id' => $in()], 'bowled', ''],
            ['wicket', ['dismissal' => 'caught', 'fielder_id' => 'B2', 'new_batsman_id' => $in()], 'caught', 'Bhanu'],
            ['wicket', ['dismissal' => 'caught', 'new_batsman_id' => $in()], 'caught', ''],
            ['wicket', ['dismissal' => 'caught', 'fielder_id' => 'B1', 'new_batsman_id' => $in()], 'caught_bowled', 'Bala'],
            ['wicket', ['dismissal' => 'lbw', 'new_batsman_id' => $in()], 'lbw', ''],
            ['wicket', ['dismissal' => 'runout', 'fielder_id' => 'B3', 'new_batsman_id' => $in()], 'runout', 'Bindu'],
            ['wicket', ['dismissal' => 'runout', 'new_batsman_id' => $in()], 'runout', ''],
            ['wicket', ['dismissal' => 'runout', 'out_role' => 'non_striker', 'new_batsman_id' => $in()], 'runout', ''],
            ['wicket', ['dismissal' => 'stumped', 'fielder_id' => 'B2', 'new_batsman_id' => $in()], 'stumped', 'Bhanu'],
            ['wicket', ['dismissal' => 'hit wicket', 'new_batsman_id' => $in()], 'other_out', ''],
            ['wicket', ['dismissal' => 'retired hurt', 'new_batsman_id' => $in()], 'retired_hurt', ''],
            ['wicket', ['dismissal' => 'retired out', 'new_batsman_id' => $in()], 'retired_out', ''],
            // A wicket scored before the app asked how (old balls): still a sentence.
            ['wicket', ['new_batsman_id' => $in()], 'other_out', ''],
        ];

        $match = $this->match(array_map(fn (array $b): array => [$b[0], $b[1]], $balls));
        $feed = $this->ballsOldestFirst($match);

        self::assertCount(count($balls), $feed, 'one feed line per scored ball');

        foreach ($balls as $i => [$type, $payload, $bank, $fielder]) {
            $line = $feed[$i];
            $label = "ball #{$i} ({$type} ".json_encode($payload).')';
            $text = (string) $line['text'];

            // The batter the line is about: the striker, or — on a wicket — whoever is out.
            $batter = $line['wicket'] ? $this->nameOf((string) $line['playerId']) : (string) $line['striker'];
            self::assertNotSame('', $batter, "$label has a batter");

            $runs = match ($type) {
                'runs' => (int) $payload['value'],
                'wide', 'bye', 'legbye' => (int) $payload['value'],
                'noball' => (int) $payload['runs_off_bat'] + ($bank === 'noball_runs' ? 0 : 1),
                default => 0,
            };
            $allowed = $this->rendered($bank, [
                '{batter}' => $batter, '{bowler}' => 'Bala', '{fielder}' => $fielder,
                '{team}' => 'Ants', '{runs}' => (string) $runs,
            ]);

            self::assertContains($text, $allowed, "$label reads from the “{$bank}” list, got: $text");
            self::assertStringNotContainsString('{', $text, "$label left a blank unfilled");
            self::assertStringNotContainsString('  ', $text, "$label has a gap where a name should be");
            self::assertNotSame($line['shorthand'], $text, "$label fell back to the shorthand");
        }

        // Retired hurt is not out — never an "OUT!" line for it.
        $hurt = $feed[24]['text'];
        self::assertStringNotContainsStringIgnoringCase('OUT!', $hurt);

        // The run-out at the bowler's end names the NON-striker, not the batter on strike.
        $nonStrikerOut = $feed[21];
        self::assertNotSame($nonStrikerOut['striker'], $this->nameOf((string) $nonStrikerOut['playerId']));
        self::assertStringContainsString($this->nameOf((string) $nonStrikerOut['playerId']), $nonStrikerOut['text']);
    }

    // ── Stability ─────────────────────────────────────────────────────────────

    public function test_a_refresh_never_changes_a_line(): void
    {
        $match = $this->match([['runs', ['value' => 4]], ['runs', ['value' => 0]], ['wide', ['value' => 1]]]);

        self::assertSame(
            array_column($this->ballsOldestFirst($match), 'text'),
            array_column($this->ballsOldestFirst($match), 'text'),
        );
    }

    public function test_back_to_back_boundaries_never_repeat_a_line(): void
    {
        $match = $this->match(array_fill(0, 5, ['runs', ['value' => 4]]));
        $texts = array_column($this->ballsOldestFirst($match), 'text');

        self::assertCount(5, array_unique($texts), 'five fours, five different lines: '.implode(' | ', $texts));
    }

    public function test_a_line_stored_by_the_old_ai_writer_is_ignored(): void
    {
        $match = $this->match([['runs', ['value' => 6]]]);
        DB::table('match_actions')->where('match_id', $match->id)->where('action_type', 'runs')
            ->update(['commentary' => 'An old AI-written line.']);

        $text = $this->ballsOldestFirst($match)[0]['text'];

        self::assertNotSame('An old AI-written line.', $text);
        self::assertContains($text, $this->rendered('six', [
            '{batter}' => 'Asha', '{bowler}' => 'Bala', '{fielder}' => '', '{team}' => 'Ants', '{runs}' => '6',
        ]));
    }

    // ── Missing names ─────────────────────────────────────────────────────────

    public function test_no_bowler_recorded_still_gives_a_sentence_without_a_gap(): void
    {
        $match = $this->match([['runs', ['value' => 4]], ['runs', ['value' => 0]]], bowler: null);

        foreach ($this->ballsOldestFirst($match) as $line) {
            self::assertStringNotContainsString('{', $line['text']);
            self::assertStringNotContainsString('  ', $line['text']);
            self::assertStringContainsString('Asha', $line['text']);
        }
    }

    public function test_when_no_line_fits_the_ball_falls_back_to_the_scorers_shorthand(): void
    {
        // Every caught line needs a fielder; this catch has none recorded.
        AppSetting::set(PlatformRules::storageKey('text_commentary.caught'), "{fielder} takes it!\n{fielder} holds on.", PlatformRules::GROUP);
        $match = $this->match([['wicket', ['dismissal' => 'caught', 'new_batsman_id' => 'A3']]]);

        $line = $this->ballsOldestFirst($match)[0];

        self::assertSame($line['shorthand'], $line['text']);
    }

    // ── /control ──────────────────────────────────────────────────────────────

    public function test_lines_written_in_control_replace_the_built_in_ones(): void
    {
        AppSetting::set(PlatformRules::storageKey('text_commentary.six'), '{batter} sends {bowler} into orbit for {team}!', PlatformRules::GROUP);
        $match = $this->match([['runs', ['value' => 6]]]);

        self::assertSame('Asha sends Bala into orbit for Ants!', $this->ballsOldestFirst($match)[0]['text']);
    }

    public function test_an_emptied_list_in_control_goes_back_to_the_built_in_lines(): void
    {
        AppSetting::set(PlatformRules::storageKey('text_commentary.four'), '   ', PlatformRules::GROUP);
        $match = $this->match([['runs', ['value' => 4]]]);

        self::assertContains($this->ballsOldestFirst($match)[0]['text'], $this->rendered('four', [
            '{batter}' => 'Asha', '{bowler}' => 'Bala', '{fielder}' => '', '{team}' => 'Ants', '{runs}' => '4',
        ]));
    }

    public function test_every_list_has_a_control_field_and_built_in_lines(): void
    {
        foreach (TemplateCommentary::BANKS as $bank) {
            self::assertTrue(PlatformRules::exists("text_commentary.$bank"), "/control field for $bank");
            self::assertNotEmpty(TemplateCommentary::lines($bank), "built-in lines for $bank");
        }
        self::assertFalse(PlatformRules::exists('text_commentary.mode'), 'there is no AI switch any more');
    }

    public function test_the_control_page_shows_the_lists(): void
    {
        $admin = User::create(['name' => 'Admin', 'email' => 'admin@haraan.test', 'password' => Hash::make('secret123'), 'role' => 'ADMIN', 'status' => 'active']);
        $this->actingAs($admin);
        \Filament\Facades\Filament::setCurrentPanel(\Filament\Facades\Filament::getPanel('control'));

        $this->get('/control/game-hub/live-commentary-rules')
            ->assertOk()
            ->assertSee('Ball-by-ball text commentary')
            ->assertSee('Wicket: caught &amp; bowled', false)
            ->assertSee('Retired hurt (not out)');
    }

    // ── Helpers ───────────────────────────────────────────────────────────────

    /** @param  list<array{0: string, 1: array<string, mixed>}>  $log */
    private function match(array $log, ?string $bowler = 'B1'): LiveMatch
    {
        $creator = User::create([
            'name' => 'Scorer', 'email' => 'scorer'.uniqid().'@haraan.test', 'password' => Hash::make('secret123'),
            'role' => 'user', 'status' => 'active', 'player_id' => 'HRN'.random_int(1000, 9999), 'is_guest' => false,
        ]);
        $m = LiveMatch::create([
            'title' => 'Ants vs Bees', 'home' => 'ANT', 'away' => 'BEE', 'home_full' => 'Ants', 'away_full' => 'Bees',
            'home_score' => 0, 'away_score' => 0, 'status' => 'Live', 'sport' => 'cricket', 'user_id' => $creator->id,
            'home_squad' => self::SQUAD_HOME, 'away_squad' => self::SQUAD_AWAY,
        ]);

        $start = ['batting_team' => 1, 'striker_id' => 'A1', 'non_striker_id' => 'A2'];
        if ($bowler !== null) {
            $start['bowler_id'] = $bowler;
        }
        foreach ([['start', $start], ...$log] as [$type, $payload]) {
            DB::table('match_actions')->insert([
                'match_id' => $m->id, 'action_type' => $type, 'payload' => json_encode($payload),
                'created_by' => $creator->id, 'created_at' => now(), 'updated_at' => now(),
            ]);
        }

        return $m;
    }

    /** @return list<array<string, mixed>> the feed's ball lines, in the order they were bowled */
    private function ballsOldestFirst(LiveMatch $m): array
    {
        $feed = app(LiveMatchController::class)->commentaryFeed($m);
        $balls = array_values(array_filter($feed, fn (array $e): bool => ($e['kind'] ?? '') === 'ball'));

        return array_reverse($balls);
    }

    private function nameOf(string $id): string
    {
        foreach ([...self::SQUAD_HOME, ...self::SQUAD_AWAY] as $p) {
            if ($p['id'] === $id) {
                return $p['name'];
            }
        }

        return '';
    }

    /**
     * Every sentence a list can produce for these names, skipping lines that need a name
     * that is missing — exactly the set the writer is allowed to pick from.
     *
     * @param  array<string, string>  $values
     * @return list<string>
     */
    private function rendered(string $bank, array $values): array
    {
        $out = [];
        foreach (TemplateCommentary::lines($bank) as $line) {
            foreach ($values as $tag => $value) {
                if ($value === '' && str_contains($line, $tag)) {
                    continue 2;
                }
            }
            $text = trim((string) preg_replace('/\s{2,}/u', ' ', strtr($line, $values)));
            $out[] = mb_strtoupper(mb_substr($text, 0, 1)).mb_substr($text, 1);
        }

        return $out;
    }
}
