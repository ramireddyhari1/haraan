<?php

declare(strict_types=1);

namespace App\Console\Commands;

use App\Models\User;
use App\Services\AvatarCutout;
use Illuminate\Console\Command;

/** Makes the background-free copy, and the small WebP copies, of every AI avatar that lacks them. */
class MakeAvatarCutouts extends Command
{
    protected $signature = 'avatars:cutouts {--force : Remake cut-outs that already exist}';

    protected $description = 'Make the transparent (background-free) copy of each AI player avatar';

    public function handle(): int
    {
        $made = 0;
        $skipped = 0;
        User::query()->whereNotNull('player_avatar')->where('player_avatar', '!=', '')
            ->orderBy('id')->each(function (User $u) use (&$made, &$skipped): void {
                if (! $this->option('force') && AvatarCutout::existing($u->player_avatar) !== '') {
                    // Already cut: only its small WebP copies may be missing (a no-op when current).
                    if (($n = AvatarCutout::makeCopies($u->player_avatar)) > 0) {
                        $this->line("copies {$u->player_id} {$n}");
                    }
                    $skipped++;

                    return;
                }
                $url = AvatarCutout::make($u->player_avatar);
                $this->line(($url !== '' ? 'made   ' : 'FAILED ') . $u->player_id . ' ' . $url);
                $url !== '' ? $made++ : null;
            });
        $this->info("{$made} made, {$skipped} already there.");

        return self::SUCCESS;
    }
}
