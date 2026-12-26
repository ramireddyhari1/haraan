<?php

declare(strict_types=1);

namespace App\Services;

use App\Models\User;
use App\Support\ContactPrefill;
use Illuminate\Database\UniqueConstraintViolationException;
use Illuminate\Support\Facades\DB;
use Illuminate\Support\Facades\Schema;

/**
 * Folds a duplicate account into the one the person keeps — typically someone who
 * signed up once by phone and once with Google.
 *
 * Every row that points at the duplicate through a foreign key to users.id is moved to
 * the kept account: bookings, payments, posts, follows, chats, rewards, memberships and
 * the rest. The tables are found from the schema, so a table added next month is covered
 * without editing this file. Match XP (keyed by Player ID) moves too.
 *
 * A row that would collide with one the kept account already has (both accounts liked
 * the same post, both follow the same player) is left behind on the duplicate. So is a
 * row that would make the account point at itself (one account following the other).
 * The duplicate is then erased with {@see AccountEraser}, so it can never sign in again,
 * and remembers where it went (users.merged_into_id).
 *
 * Not moved: names inside old match squads (they are stored as text in each match), and
 * sign-in devices/tokens — the person signs in again on the kept account.
 */
final class AccountMerger
{
    /** Tables whose rows stay with the duplicate and are cleared by the eraser. */
    private const SKIP_TABLES = [
        'users',               // self-references (partner parent) are not "this person's data"
        'admin_actions',       // the audit trail records who did what; never rewritten
        'sessions',
        'device_tokens',
        'member_devices',
        'remembered_logins',
        'personal_access_tokens',
        'xp_adjustments',      // moved below, with its player_id
    ];

    /** Profile fields copied onto the kept account only where it has nothing. */
    private const FILL_BLANKS = [
        'district', 'state', 'gender', 'date_of_birth', 'primary_sport', 'batting_style',
        'bowling_style', 'player_role', 'playing_style', 'nationality', 'birth_place', 'height',
    ];

    public function __construct(private readonly AccountEraser $eraser) {}

    /**
     * What would move, per table.column, without changing anything.
     *
     * @return array<string,int>
     */
    public function preview(User $duplicate, User $keep): array
    {
        $out = [];
        foreach ($this->userReferences() as [$table, $column, $others]) {
            $n = $this->movableQuery($table, $column, $others, $duplicate, $keep)->count();
            if ($n > 0) {
                $out["{$table}.{$column}"] = $n;
            }
        }
        if (filled($duplicate->player_id) && Schema::hasTable('match_xp_ledger')) {
            $n = DB::table('match_xp_ledger')->where('player_id', $duplicate->player_id)->count();
            if ($n > 0) {
                $out['match_xp_ledger.player_id'] = $n;
            }
        }

        return $out;
    }

    /**
     * @return array{moved: array<string,int>, left_behind: array<string,int>, filled: list<string>}
     */
    public function merge(User $duplicate, User $keep): array
    {
        if ((int) $duplicate->id === (int) $keep->id) {
            throw new \InvalidArgumentException('An account cannot be merged into itself.');
        }
        if (! $keep->isAccountActive() || strtoupper((string) $keep->status) === 'DELETED') {
            throw new \InvalidArgumentException('The account you keep must be active.');
        }

        $moved = [];
        $left = [];
        $filled = [];

        DB::transaction(function () use ($duplicate, $keep, &$moved, &$left, &$filled): void {
            foreach ($this->userReferences() as [$table, $column, $others]) {
                [$m, $l] = $this->moveRows($table, $column, $others, $duplicate, $keep);
                if ($m > 0) {
                    $moved["{$table}.{$column}"] = $m;
                }
                if ($l > 0) {
                    $left["{$table}.{$column}"] = $l;
                }
            }

            // Match XP and hand corrections are keyed by Player ID.
            $oldPid = (string) $duplicate->player_id;
            $newPid = (string) $keep->player_id;
            if ($oldPid !== '' && $newPid !== '') {
                if (Schema::hasTable('match_xp_ledger')) {
                    [$m, $l] = $this->moveByKey('match_xp_ledger', 'player_id', $oldPid, $newPid);
                    $m > 0 && $moved['match_xp_ledger.player_id'] = $m;
                    $l > 0 && $left['match_xp_ledger.player_id'] = $l;
                }
                if (Schema::hasTable('xp_adjustments')) {
                    $n = DB::table('xp_adjustments')->where('user_id', $duplicate->id)
                        ->update(['user_id' => $keep->id, 'player_id' => $newPid]);
                    $n > 0 && $moved['xp_adjustments.user_id'] = $n;
                }
            }

            // Profile details the kept account lacks. Pictures are handed over before the
            // eraser runs, because it deletes the duplicate's picture file.
            $dupFresh = User::query()->findOrFail($duplicate->id);
            $handOver = [];
            foreach (self::FILL_BLANKS as $col) {
                if (Schema::hasColumn('users', $col) && blank($keep->{$col}) && filled($dupFresh->{$col})) {
                    $handOver[$col] = $dupFresh->getRawOriginal($col);
                }
            }
            foreach (['avatar', 'player_avatar'] as $col) {
                if (Schema::hasColumn('users', $col) && blank($keep->{$col}) && filled($dupFresh->{$col})) {
                    // The AI avatar travels with the face photo it was made from.
                    $with = $col === 'player_avatar' ? ['player_avatar', 'player_avatar_at', 'face_photo'] : [$col];
                    foreach ($with as $c) {
                        if (Schema::hasColumn('users', $c)) {
                            $handOver[$c] = $dupFresh->getRawOriginal($c);
                            DB::table('users')->where('id', $dupFresh->id)->update([$c => null]);
                            $dupFresh->{$c} = null;
                        }
                    }
                }
            }
            $phone = (string) $dupFresh->phone;
            $email = (string) $dupFresh->email;
            $username = (string) $dupFresh->username;

            $this->eraser->erase($dupFresh);

            // Unique contact details can only move once the duplicate has let go of them.
            DB::table('users')->where('id', $dupFresh->id)->update(['username' => null, 'merged_into_id' => $keep->id]);
            if ($phone !== '' && blank($keep->phone)) {
                $handOver['phone'] = $phone;
            }
            if (ContactPrefill::isRealEmail($email) && ! ContactPrefill::isRealEmail($keep->email)) {
                $handOver['email'] = $email;
            }
            if ($username !== '' && blank($keep->username)) {
                $handOver['username'] = $username;
            }
            if ($handOver !== []) {
                DB::table('users')->where('id', $keep->id)->update($handOver);
                $filled = array_keys($handOver);
            }
        });

        $keep->refresh();
        if (filled($keep->player_id)) {
            PlayerXpLedgerService::reaggregatePlayerXp((string) $keep->player_id);
        }
        $keep->recalculateKpiMetrics();

        return ['moved' => $moved, 'left_behind' => $left, 'filled' => $filled];
    }

    /**
     * Every (table, column) with a foreign key to users.id, plus the other user columns
     * on the same table (to avoid making an account point at itself).
     *
     * @return list<array{0:string,1:string,2:list<string>}>
     */
    public function userReferences(): array
    {
        $refs = [];
        foreach (Schema::getTables() as $t) {
            $table = (string) ($t['name'] ?? '');
            if ($table === '' || in_array($table, self::SKIP_TABLES, true) || str_starts_with($table, 'sqlite_')) {
                continue;
            }
            $cols = [];
            foreach (Schema::getForeignKeys($table) as $fk) {
                if (($fk['foreign_table'] ?? null) === 'users' && count($fk['columns'] ?? []) === 1
                    && ($fk['foreign_columns'][0] ?? 'id') === 'id') {
                    $cols[] = (string) $fk['columns'][0];
                }
            }
            $cols = array_values(array_unique($cols));
            foreach ($cols as $c) {
                $refs[] = [$table, $c, array_values(array_diff($cols, [$c]))];
            }
        }

        return $refs;
    }

    private function movableQuery(string $table, string $column, array $others, User $dup, User $keep): \Illuminate\Database\Query\Builder
    {
        $q = DB::table($table)->where($column, $dup->id);
        foreach ($others as $o) {
            // Would end up as "kept account follows/blocks/messages itself".
            $q->where(fn ($w) => $w->whereNull($o)->orWhere($o, '!=', $keep->id));
        }

        return $q;
    }

    /** @return array{0:int,1:int} moved, left behind */
    private function moveRows(string $table, string $column, array $others, User $dup, User $keep): array
    {
        $total = DB::table($table)->where($column, $dup->id)->count();
        if ($total === 0) {
            return [0, 0];
        }

        try {
            $moved = DB::transaction(fn () => $this->movableQuery($table, $column, $others, $dup, $keep)
                ->update([$column => $keep->id]));

            return [$moved, $total - $moved];
        } catch (UniqueConstraintViolationException) {
            // Fall through: move row by row and keep the ones that collide.
        }

        if (! Schema::hasColumn($table, 'id')) {
            return [0, $total];
        }

        $moved = 0;
        foreach ($this->movableQuery($table, $column, $others, $dup, $keep)->pluck('id') as $id) {
            try {
                DB::transaction(fn () => DB::table($table)->where('id', $id)->update([$column => $keep->id]));
                $moved++;
            } catch (UniqueConstraintViolationException) {
                // The kept account already has this one.
            }
        }

        return [$moved, $total - $moved];
    }

    /** @return array{0:int,1:int} */
    private function moveByKey(string $table, string $column, string $from, string $to): array
    {
        $ids = DB::table($table)->where($column, $from)->pluck('id');
        $moved = 0;
        foreach ($ids as $id) {
            try {
                DB::transaction(fn () => DB::table($table)->where('id', $id)->update([$column => $to]));
                $moved++;
            } catch (UniqueConstraintViolationException) {
                // Both accounts were in the same match; the kept one's row stands.
            }
        }

        return [$moved, $ids->count() - $moved];
    }
}
