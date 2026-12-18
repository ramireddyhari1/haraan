<?php

declare(strict_types=1);

namespace App\Services\Tournaments;

use App\Models\LiveMatch;
use App\Models\SavedTeam;
use App\Models\Tournament;
use App\Models\TournamentTeam;
use App\Models\User;
use Illuminate\Support\Facades\DB;
use InvalidArgumentException;

/**
 * Running a tournament: entering teams, drawing fixtures, the next knockout round, single
 * games. The host does it from the app (TournamentBoardController), Haraan from /control —
 * both through here, so the two can never disagree about what is allowed. A refusal is an
 * InvalidArgumentException carrying the sentence to show.
 */
final class TournamentManager
{
    public const MAX_TEAMS = 64;

    public const MAX_SQUAD = 30;

    public const MAX_GAMES = 400;

    /** @param  array<int, array<string, mixed>>  $members */
    public function addTeam(Tournament $t, string $name, ?string $emblem, array $members, ?User $by): TournamentTeam
    {
        if (TournamentTeam::query()->where('tournament_id', $t->id)->count() >= self::MAX_TEAMS) {
            throw new InvalidArgumentException('A tournament can have up to '.self::MAX_TEAMS.' teams.');
        }
        $this->assertNameFree($t, $name, null);

        return TournamentTeam::query()->create([
            'tournament_id' => $t->id,
            'name' => $name,
            'emblem' => $emblem,
            'members' => self::cleanMembers($members),
            'sort' => (int) TournamentTeam::query()->where('tournament_id', $t->id)->max('sort') + 1,
            'created_by' => $by?->id,
        ]);
    }

    /**
     * Rename a team or change its squad. Games not yet started take the new squad and name;
     * a game already started keeps the line-up it was played with.
     *
     * @param  array<int, array<string, mixed>>  $members
     */
    public function updateTeam(TournamentTeam $tt, string $name, ?string $emblem, array $members): TournamentTeam
    {
        $this->assertNameFree($tt->tournament, $name, $tt->id);

        return DB::transaction(function () use ($tt, $name, $emblem, $members): TournamentTeam {
            $tt->fill(['name' => $name, 'emblem' => $emblem, 'members' => self::cleanMembers($members)])->save();
            $tt->refresh();
            $squad = TournamentBoard::squadFor($tt, false);
            $bench = TournamentBoard::squadFor($tt, true);
            $upcoming = LiveMatch::query()->where('tournament_id', $tt->tournament_id)
                ->whereRaw('lower(status) = ?', ['scheduled'])
                ->where(fn ($q) => $q->where('tournament_home_team_id', $tt->id)->orWhere('tournament_away_team_id', $tt->id))
                ->get();
            foreach ($upcoming as $m) {
                $side = (int) $m->tournament_home_team_id === (int) $tt->id ? 'home' : 'away';
                $state = (array) ($m->sport_state ?? []);
                $benches = (array) ($state['bench'] ?? []);
                $benches[$side] = $bench;
                $state['bench'] = array_filter($benches) === [] ? null : $benches;
                $m->forceFill([
                    $side => TournamentBoard::shortName($tt->name),
                    $side.'_full' => $tt->name,
                    $side.'_emblem' => $tt->emblem,
                    $side.'_squad' => $squad,
                    'title' => ($side === 'home' ? $tt->name : ($m->home_full ?: $m->home)).' vs '.($side === 'away' ? $tt->name : ($m->away_full ?: $m->away)),
                    'sport_state' => array_filter($state, static fn ($v) => $v !== null),
                ])->save();
            }

            return $tt;
        });
    }

    /** Only before the team has played. */
    public function removeTeam(TournamentTeam $tt): void
    {
        $theirs = LiveMatch::query()->where('tournament_id', $tt->tournament_id)
            ->where(fn ($q) => $q->where('tournament_home_team_id', $tt->id)->orWhere('tournament_away_team_id', $tt->id));
        if ((clone $theirs)->whereRaw('lower(status) != ?', ['scheduled'])->exists()) {
            throw new InvalidArgumentException($tt->name.' has already played. A team that has played stays in the tournament.');
        }

        DB::transaction(function () use ($theirs, $tt): void {
            (clone $theirs)->delete();
            $tt->delete();
        });
    }

    /**
     * Every league game (each team plays each other once) or, for a knockout, the first
     * round. Only once: after that games are added one at a time.
     *
     * @return int games drawn
     */
    public function generate(Tournament $t): int
    {
        $this->assertFixtures($t);
        $teams = TournamentTeam::query()->where('tournament_id', $t->id)->orderBy('sort')->orderBy('id')->get();
        if ($teams->count() < 2) {
            throw new InvalidArgumentException('Add at least two teams first.');
        }
        $short = $teams->filter(fn (TournamentTeam $tt) => count($tt->playingEleven()) < 2)->pluck('name')->all();
        if ($short !== []) {
            throw new InvalidArgumentException('Each team needs at least two players: '.implode(', ', $short).'.');
        }
        if (LiveMatch::query()->where('tournament_id', $t->id)->exists()) {
            throw new InvalidArgumentException('Fixtures are already drawn. Add more games one at a time.');
        }

        $pairs = [];
        if (TournamentBoard::hasTable($t)) {
            $pairs = TournamentBoard::roundRobin($teams->all());
            $stage = 'league';
        } else {
            $list = $teams->values()->all();
            for ($i = 0; $i + 1 < count($list); $i += 2) {
                $pairs[] = [$list[$i], $list[$i + 1]];
            }
            $stage = TournamentBoard::firstKnockoutStage(count($list));
        }

        DB::transaction(function () use ($t, $pairs, $stage): void {
            $no = TournamentBoard::nextMatchNo($t);
            foreach ($pairs as [$home, $away]) {
                TournamentBoard::createFixture($t, $home, $away, $stage, $no++);
            }
        });

        return count($pairs);
    }

    /** The next knockout round: from the table after the league, or from the winners. */
    public function nextRound(Tournament $t): int
    {
        $this->assertFixtures($t);

        return DB::transaction(function () use ($t): int {
            $teams = TournamentTeam::query()->where('tournament_id', $t->id)->orderBy('sort')->orderBy('id')->lockForUpdate()->get();
            $fixtures = TournamentBoard::fixtures($t);
            $table = TournamentBoard::hasTable($t) ? TournamentBoard::pointsTable($t, $teams->all(), $fixtures) : [];
            $next = TournamentBoard::progress($t, $teams, $fixtures, $table)['next'];
            if ($next === null || $next['pairs'] === []) {
                throw new InvalidArgumentException('The next round can\'t be drawn yet.');
            }
            $no = TournamentBoard::nextMatchNo($t);
            foreach ($next['pairs'] as [$home, $away]) {
                TournamentBoard::createFixture($t, $home, $away, $next['stage'], $no++);
            }

            return count($next['pairs']);
        });
    }

    public function addFixture(Tournament $t, int $homeId, int $awayId, string $stage): LiveMatch
    {
        $this->assertFixtures($t);
        if ($homeId === $awayId) {
            throw new InvalidArgumentException('Pick two different teams.');
        }
        if (! array_key_exists($stage, TournamentBoard::STAGES)) {
            throw new InvalidArgumentException('Pick a stage.');
        }
        $home = TournamentTeam::query()->where('tournament_id', $t->id)->find($homeId);
        $away = TournamentTeam::query()->where('tournament_id', $t->id)->find($awayId);
        if ($home === null || $away === null) {
            throw new InvalidArgumentException('Pick two teams from this tournament.');
        }
        foreach ([$home, $away] as $tt) {
            if (count($tt->playingEleven()) < 2) {
                throw new InvalidArgumentException($tt->name.' needs at least two players.');
            }
        }
        if (LiveMatch::query()->where('tournament_id', $t->id)->count() >= self::MAX_GAMES) {
            throw new InvalidArgumentException('This tournament has as many games as it can hold.');
        }

        return TournamentBoard::createFixture($t, $home, $away, $stage, TournamentBoard::nextMatchNo($t));
    }

    /** A game that hasn't started. */
    public function removeFixture(LiveMatch $m): void
    {
        if (strtolower((string) $m->status) !== 'scheduled') {
            throw new InvalidArgumentException('This game has started, so it stays.');
        }
        $m->delete();
    }

    /**
     * Hand the tournament to another player: they run it in the app from now on, and the
     * games not yet started go with it (a started game stays with whoever is scoring it).
     *
     * @return int games moved
     */
    public function transfer(Tournament $t, User $to): int
    {
        return DB::transaction(function () use ($t, $to): int {
            $t->forceFill(['user_id' => $to->id])->save();

            return LiveMatch::query()->where('tournament_id', $t->id)
                ->whereRaw('lower(status) = ?', ['scheduled'])
                ->update(['user_id' => $to->id]);
        });
    }

    public function assertFixtures(Tournament $t): void
    {
        if (TournamentBoard::supportsFixtures($t)) {
            return;
        }

        throw new InvalidArgumentException(strtolower((string) $t->sport) === 'cricket'
            ? 'Fixtures work for limited-overs formats for now.'
            : 'Fixtures are for cricket tournaments for now.');
    }

    private function assertNameFree(Tournament $t, string $name, ?int $exceptId): void
    {
        $taken = TournamentTeam::query()->where('tournament_id', $t->id)->where('name_key', SavedTeam::keyFor($name))
            ->when($exceptId !== null, fn ($q) => $q->whereKeyNot($exceptId))->exists();
        if ($taken) {
            throw new InvalidArgumentException('There is already a team called "'.trim($name).'" in this tournament.');
        }
    }

    /**
     * Names trimmed, blanks dropped, one captain and one vice-captain at most, and an id kept
     * only when it is a real Haraan player — a guest is a name with no id.
     *
     * @param  array<int, array<string, mixed>>  $members
     * @return array<int, array<string, mixed>>
     */
    public static function cleanMembers(array $members): array
    {
        $ids = array_values(array_filter(array_map(fn ($m) => trim((string) ($m['id'] ?? '')), $members)));
        $real = $ids === [] ? collect() : User::query()->whereIn('player_id', $ids)->pluck('name', 'player_id');

        $out = [];
        $seen = [];
        $captain = false;
        $vice = false;
        foreach ($members as $m) {
            $name = trim((string) preg_replace('/\s+/u', ' ', (string) ($m['name'] ?? '')));
            if ($name === '') {
                continue;
            }
            $pid = trim((string) ($m['id'] ?? ''));
            $pid = ($pid !== '' && $real->has($pid)) ? $pid : null;
            $dupKey = $pid ?? 'name:'.mb_strtolower($name);
            if (isset($seen[$dupKey])) {
                continue;
            }
            $seen[$dupKey] = true;

            $entry = ['id' => $pid, 'name' => $name];
            if (! empty($m['isCaptain']) && ! $captain) {
                $entry['isCaptain'] = true;
                $captain = true;
            } elseif (! empty($m['isViceCaptain']) && ! $vice) {
                $entry['isViceCaptain'] = true;
                $vice = true;
            }
            if (! empty($m['isBench'])) {
                $entry['isBench'] = true;
            }
            $out[] = $entry;
        }

        return $out;
    }
}
