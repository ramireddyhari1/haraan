<?php

declare(strict_types=1);

namespace App\Services;

use App\Models\User;
use Illuminate\Support\Facades\DB;
use Illuminate\Support\Facades\Schema;

/**
 * Everything Haraan holds about one person, as one JSON file — for a "send me my data"
 * request. Built from the same schema walk as {@see AccountMerger}, so a new table that
 * points at users is included without editing this file.
 *
 * Left out: secrets (passwords, tokens, 2FA keys), sign-in sessions, and the team's own
 * internal notes and audit log about the person.
 */
final class UserDataExport
{
    private const SKIP_TABLES = [
        'admin_actions', 'user_notes', 'sessions', 'device_tokens', 'remembered_logins',
        'personal_access_tokens', 'member_devices',
    ];

    /** Column names never written to the file. */
    private const SECRET = '/(password|token|secret|recovery_codes|otp|signature|face_photo)/i';

    /** Per table, so one enormous table can't make the file unusable. */
    private const ROW_CAP = 5000;

    public function __construct(private readonly AccountMerger $merger) {}

    /** @return array<string,mixed> */
    public function build(User $user): array
    {
        $profile = $this->clean((array) DB::table('users')->where('id', $user->id)->first());

        $tables = [];
        foreach ($this->merger->userReferences() as [$table, $column]) {
            if (in_array($table, self::SKIP_TABLES, true)) {
                continue;
            }
            $rows = DB::table($table)->where($column, $user->id)->limit(self::ROW_CAP)->get();
            if ($rows->isEmpty()) {
                continue;
            }
            $tables["{$table} ({$column})"] = $rows->map(fn ($r) => $this->clean((array) $r))->all();
        }

        if (filled($user->player_id) && Schema::hasTable('match_xp_ledger')) {
            $rows = DB::table('match_xp_ledger')->where('player_id', $user->player_id)->limit(self::ROW_CAP)->get();
            if ($rows->isNotEmpty()) {
                $tables['match_xp_ledger (player_id)'] = $rows->map(fn ($r) => (array) $r)->all();
            }
        }

        return [
            'exported_at' => now()->toIso8601String(),
            'account' => $profile,
            'data' => $tables,
        ];
    }

    /** @param array<string,mixed> $row */
    private function clean(array $row): array
    {
        return array_filter($row, fn (string $k): bool => ! preg_match(self::SECRET, $k), ARRAY_FILTER_USE_KEY);
    }
}
