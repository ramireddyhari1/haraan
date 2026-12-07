<?php

declare(strict_types=1);

namespace App\Services;

use App\Support\PlatformRules;

/**
 * Ball-by-ball commentary: a commentator's sentence picked from a phrase bank and filled
 * with the names from the delivery. No AI is involved — it replaced the Gemini writer.
 *
 *   "{bowler} delivers and {batter} launches it over the boundary for a glorious six for {team}."
 *
 * The banks live in /control → GameHub → Commentary rules (one line per row), so the words
 * can be changed without a release. Built-in defaults below are what an empty field means.
 *
 * Free, instant, needs no key, and can't invent a fact: every word that isn't in the bank
 * comes from the scorer's own taps.
 *
 * Picking is deterministic per ball (seeded by the action id), so a refresh never rewrites
 * the line under the reader and two people watching see the same sentence.
 */
final class TemplateCommentary
{
    /** Phrase bank keys, in the order /control shows them. */
    public const BANKS = [
        'dot', 'single', 'runs', 'four', 'six', 'wide', 'noball', 'noball_runs', 'byes', 'legbyes',
        'bowled', 'caught', 'caught_bowled', 'lbw', 'runout', 'stumped', 'other_out',
        'retired_hurt', 'retired_out',
    ];

    /**
     * The line a ball shows: a pre-written sentence, or the scorer's shorthand when no line in
     * the bank fits (a name the scorer didn't record, or an empty bank).
     *
     * @param  string  $shorthand  the scorer's terse line, always available
     * @param  array<string, mixed>  $facts  see {@see self::line()}
     * @param  list<string>  $recent  lines shown on the last few balls, not to be repeated
     */
    public static function choose(string $shorthand, array $facts, array $recent = []): string
    {
        return self::line($facts, $recent) ?? $shorthand;
    }

    /**
     * Write the sentence for one delivery, or null when nothing fits (the caller shows the
     * shorthand then).
     *
     * @param  array{
     *   type: string, runs?: int, extras?: int, how?: string,
     *   batter?: string, bowler?: string, fielder?: string, team?: string, seed?: int|string
     * }  $facts  `type` is the scored action (runs|wide|noball|bye|legbye|wicket); `how`
     *            the dismissal (CricketRules::dismissal) for a wicket.
     */
    public static function line(array $facts, array $recent = []): ?string
    {
        $bank = self::bankFor($facts);
        if ($bank === null) {
            return null;
        }

        $values = [
            '{batter}' => trim((string) ($facts['batter'] ?? '')),
            '{bowler}' => trim((string) ($facts['bowler'] ?? '')),
            '{fielder}' => trim((string) ($facts['fielder'] ?? '')),
            '{team}' => trim((string) ($facts['team'] ?? '')),
            // A no ball hit for runs talks about the runs off the bat ("smashes it for six");
            // everywhere else {runs} is what the ball added to the total.
            '{runs}' => (string) max(0, (int) ($facts['runs'] ?? 0)
                + ($bank === 'noball_runs' ? 0 : (int) ($facts['extras'] ?? 0))),
        ];

        // Only lines whose every blank can be filled: a sentence with "{fielder}" left in it,
        // or with the name simply missing ("and  takes a fine catch"), is worse than terse.
        $usable = array_values(array_filter(
            self::lines($bank),
            static function (string $line) use ($values): bool {
                foreach ($values as $tag => $value) {
                    if ($value === '' && str_contains($line, $tag)) {
                        return false;
                    }
                }

                return true;
            },
        ));
        if ($usable === []) {
            return null;
        }

        $seed = (string) ($facts['seed'] ?? implode('|', $values));
        $count = count($usable);
        $start = crc32($bank.'#'.$seed) % $count;

        // Step past any line the last few balls already used, so three FOURs in a row read as
        // three different shots. Still deterministic: the feed is replayed in the same order
        // every time, so the same ball always lands on the same line.
        $text = '';
        for ($i = 0; $i < $count; $i++) {
            $candidate = self::render($usable[($start + $i) % $count], $values);
            if ($i === 0) {
                $text = $candidate;
            }
            if (! in_array($candidate, $recent, true)) {
                $text = $candidate;
                break;
            }
        }

        return $text;
    }

    /** @param  array<string, string>  $values */
    private static function render(string $line, array $values): string
    {
        $text = strtr($line, $values);
        $text = preg_replace('/\s{2,}/u', ' ', $text) ?? $text;

        return self::sentenceCase(trim($text));
    }

    /** Which bank a delivery draws from. */
    private static function bankFor(array $facts): ?string
    {
        $runs = (int) ($facts['runs'] ?? 0);

        return match ((string) ($facts['type'] ?? '')) {
            'runs' => match (true) {
                $runs === 0 => 'dot',
                $runs === 1 => 'single',
                $runs === 4 => 'four',
                $runs === 6 => 'six',
                default => 'runs',
            },
            'wide' => 'wide',
            'noball' => $runs > 0 ? 'noball_runs' : 'noball',
            'bye' => 'byes',
            'legbye' => 'legbyes',
            'wicket' => match ((string) ($facts['how'] ?? '')) {
                'bowled' => 'bowled',
                // The bowler took the catch: "Kumar takes the catch. Kumar gets the wicket!"
                // reads like a typo, so a caught-and-bowled has lines of its own.
                'caught' => self::sameName($facts['fielder'] ?? '', $facts['bowler'] ?? '') ? 'caught_bowled' : 'caught',
                'lbw' => 'lbw',
                'runout' => 'runout',
                'stumped' => 'stumped',
                // Retired hurt is NOT out — the batter can come back — so it never gets an
                // "OUT!" line; retired out is out but no bowler's wicket.
                'retiredhurt' => 'retired_hurt',
                'retired', 'retiredout' => 'retired_out',
                default => 'other_out',
            },
            default => null,
        };
    }

    private static function sameName(mixed $a, mixed $b): bool
    {
        $a = mb_strtolower(trim((string) $a));

        return $a !== '' && $a === mb_strtolower(trim((string) $b));
    }

    /** @return list<string> the bank's lines, from /control or the built-in default */
    public static function lines(string $bank): array
    {
        $raw = '';
        $key = 'text_commentary.'.$bank;
        if (PlatformRules::exists($key)) {
            $raw = trim((string) PlatformRules::get($key));
        }
        if ($raw === '') {
            $raw = self::DEFAULTS[$bank] ?? '';
        }

        return array_values(array_filter(
            array_map('trim', preg_split('/\R/u', $raw) ?: []),
            static fn (string $l): bool => $l !== '',
        ));
    }

    private static function sentenceCase(string $text): string
    {
        if ($text === '') {
            return $text;
        }

        return mb_strtoupper(mb_substr($text, 0, 1)).mb_substr($text, 1);
    }

    /**
     * The built-in phrase banks. Blanks: {batter} {bowler} {fielder} {team} {runs}.
     * Written to be read aloud: one clear action, the name, and where it leaves the side.
     */
    public const DEFAULTS = [
        'dot' => "{bowler} delivers, {batter} defends it solidly back down the pitch. No run.\n"
            ."Good length from {bowler}, {batter} lets it go through to the keeper.\n"
            ."{batter} looks for the gap but finds the fielder. Dot ball.\n"
            ."Tight line from {bowler}, and {batter} can't get it away.\n"
            ."{bowler} beats the bat! {batter} plays and misses.\n"
            ."Pushed into the off side by {batter}, no run there. {bowler} keeps it tight.\n"
            ."Full and straight from {bowler}, {batter} blocks it out.",
        'single' => "{batter} works it into the gap and they scamper through for a single.\n"
            ."Nudged off the pads by {batter}, one run to {team}.\n"
            ."{bowler} to {batter}, dabbed to the off side for a quick single.\n"
            ."Pushed down to long-on, an easy single for {batter}.\n"
            ."{batter} turns it round the corner and rotates the strike.\n"
            ."Soft hands from {batter}, and {team} pick up a single.",
        'runs' => "{batter} places it into the deep and they come back for {runs}. Good running.\n"
            ."Driven into the gap by {batter}, and {team} pick up {runs} runs.\n"
            ."{bowler} to {batter}, worked away and they hurry back for {runs}.\n"
            ."Great running between the wickets, {runs} more to {team}.\n"
            ."{batter} finds the open space and they push for {runs}.",
        'four' => "{bowler} pitches it up and {batter} drives it through the covers for a cracking four!\n"
            ."Short from {bowler}, and {batter} pulls it hard to the boundary. FOUR to {team}!\n"
            ."{batter} finds the gap and it races away to the rope. FOUR!\n"
            ."Beautiful timing from {batter}, that one beats the fielder all the way to the fence.\n"
            ."{bowler} strays onto the pads and {batter} flicks it away for four.\n"
            ."Cut away fiercely by {batter}, no stopping that. Four runs for {team}!\n"
            ."Edged and it flies past the keeper! Four lucky runs for {batter}.",
        'six' => "{bowler} delivers and {batter} launches it over the boundary for a glorious six for {team}!\n"
            ."That is huge! {batter} clears the ropes with ease. SIX!\n"
            ."{batter} steps down the track and lofts {bowler} straight back over the bowler's head for six!\n"
            ."Picked up and dispatched! {batter} sends it sailing into the crowd. Maximum for {team}!\n"
            ."{bowler} drops it short and {batter} pulls it miles over midwicket. SIX!\n"
            ."What a shot! {batter} goes big and {team} get six more.",
        'wide' => "{bowler} strays down the leg side, called wide.\n"
            ."Too wide from {bowler}, the umpire stretches the arms. Extra to {team}.\n"
            ."{bowler} loses the line, that's a wide.\n"
            ."Way outside off, {batter} can't reach it. Wide ball.",
        'noball' => "No ball! {bowler} oversteps, and {team} get a free hit.\n"
            ."{bowler} has overstepped. No ball, and an extra to {team}.\n"
            ."That's a no ball from {bowler}. Free hit coming up for {batter}!",
        'noball_runs' => "No ball from {bowler}, and {batter} cashes in for {runs}! Free hit to come.\n"
            ."{bowler} oversteps and {batter} makes it count, {runs} off the bat plus the no ball for {team}.\n"
            ."Called no ball, and {batter} adds {runs} off the bat as well.",
        'byes' => "It beats everyone, keeper included, and they run through for {runs}. Byes to {team}.\n"
            ."Past the keeper, and the batters steal {runs} byes.\n"
            ."Nobody gets a glove on it, {runs} byes to {team}.",
        'legbyes' => "Off the pads and away, {team} pick up {runs} leg bye.\n"
            ."{bowler} hits the pad, and they scamper through for {runs} leg bye.\n"
            ."Deflected off the body, {runs} leg bye added to the total.",
        'bowled' => "BOWLED! {bowler} knocks the stumps over and {batter} has to walk back!\n"
            ."Clean bowled! {batter} misses and {bowler} hits the timber.\n"
            ."Through the gate! {bowler} sneaks one past {batter} and the bails go flying.\n"
            ."{bowler} rattles the stumps! A huge wicket, {batter} is gone.",
        'caught' => "OUT! {batter} goes for it and {fielder} takes a fine catch. {bowler} gets the wicket!\n"
            ."Caught! {batter} skies it and {fielder} settles under it. Gone!\n"
            ."{bowler} strikes! {batter} edges it and {fielder} makes no mistake.\n"
            ."In the air... and taken by {fielder}! {batter} has to go, a big wicket for {bowler}.\n"
            ."OUT! {batter} is caught, and {bowler} celebrates the breakthrough.",
        'caught_bowled' => "Caught and bowled! {bowler} holds on to the return catch, and {batter} is gone.\n"
            ."{batter} hits it straight back and {bowler} takes a sharp return catch!\n"
            ."Back to the bowler! {bowler} pouches it, {batter} has to walk.",
        'lbw' => "Plumb in front! {bowler} traps {batter} LBW.\n"
            ."Big appeal... and given! {batter} is out leg before to {bowler}.\n"
            ."{bowler} hits the pads and the finger goes up. {batter} is LBW.",
        'runout' => "RUN OUT! There was never a run there, and {batter} is short of the crease.\n"
            ."Direct hit from {fielder}! {batter} is run out.\n"
            ."Mix-up in the middle, and {batter} pays the price. Run out!",
        'stumped' => "Stumped! {batter} comes down the track, misses, and the keeper does the rest. {bowler} gets the wicket.\n"
            ."Lightning quick from {fielder}! {batter} is stumped off {bowler}.\n"
            ."{batter} is out of the crease and {fielder} whips the bails off. Stumped!",
        'other_out' => "OUT! {batter} has to go, and {team} lose a wicket.\n"
            ."That's a wicket! {batter} walks back to the pavilion.\n"
            ."{batter} is out. {team} need someone to steady things now.",
        'retired_hurt' => "{batter} retires hurt and walks off. {team} will hope to see {batter} back later.\n"
            ."Not out, but {batter} has to leave the field, retired hurt.\n"
            ."A blow for {team}, {batter} retires hurt.",
        'retired_out' => "{batter} retires out, and {team} send in a new batter.\n"
            ."{batter} walks off, retired out.",
    ];
}
