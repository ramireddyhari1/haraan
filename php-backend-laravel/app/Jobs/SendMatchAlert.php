<?php

declare(strict_types=1);

namespace App\Jobs;

use App\Models\LiveMatch;
use App\Services\Social\MatchNotifier;
use Illuminate\Bus\Queueable;
use Illuminate\Contracts\Queue\ShouldQueue;
use Illuminate\Foundation\Bus\Dispatchable;
use Illuminate\Queue\InteractsWithQueue;

/** One match alert (started, or a player's milestone), written off the scorer's request. */
final class SendMatchAlert implements ShouldQueue
{
    use Dispatchable;
    use InteractsWithQueue;
    use Queueable;

    public function __construct(
        public int $matchId,
        public string $kind,
        public string $playerId = '',
        public string $mark = '',
    ) {}

    public function handle(MatchNotifier $notifier): void
    {
        $match = LiveMatch::query()->find($this->matchId);
        if ($match === null) {
            return;
        }

        match ($this->kind) {
            MatchNotifier::START => $notifier->started($match),
            MatchNotifier::MILESTONE => $notifier->milestone($match, $this->playerId, $this->mark),
            default => null,
        };
    }
}
