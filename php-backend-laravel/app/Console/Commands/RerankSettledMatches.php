<?php

declare(strict_types=1);

namespace App\Console\Commands;

use App\Models\LiveMatch;
use App\Services\MatchVerificationService;
use App\Services\PlayerXpLedgerService;
use Illuminate\Console\Command;

/**
 * Re-applies the Ranked rules to every settled match — run after the rules change
 * (e.g. /control → "Unconfirmed matches count on the boards") so past matches reach
 * or leave the District / State / India boards. Safe to re-run.
 */
final class RerankSettledMatches extends Command
{
    protected $signature = 'actionboard:rerank {--reaward : Re-credit XP for every settled match (after the XP rates change)}';

    protected $description = 'Recompute ranked status + XP for settled ActionBoard matches';

    public function handle(): int
    {
        $changed = 0;
        $checked = 0;

        LiveMatch::query()
            ->where('is_private', false)
            ->whereIn('verification_status', ['settled', 'expired'])
            ->orderBy('id')
            ->chunkById(100, function ($matches) use (&$changed, &$checked): void {
                foreach ($matches as $match) {
                    $checked++;
                    if (MatchVerificationService::rerank($match)) {
                        $changed++;
                        $this->line("match {$match->id}: ranked = ".($match->is_ranked ? 'yes' : 'no'));
                    } elseif ($this->option('reaward')) {
                        // Same month, same rows replaced: only the XP amounts move.
                        PlayerXpLedgerService::award($match);
                        $changed++;
                    }
                }
            });

        $this->info("Checked {$checked} settled matches, {$changed} changed.");

        return self::SUCCESS;
    }
}
