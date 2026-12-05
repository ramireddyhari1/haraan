<?php

declare(strict_types=1);

namespace App\Console\Commands;

use App\Models\User;
use App\Services\AvatarCutout;
use Illuminate\Console\Command;

/** Makes the background-free copy of every AI avatar that does not have one yet. */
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
