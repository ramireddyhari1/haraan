<x-filament-panels::page>
    <form wire:submit="save">
        {{ $this->form }}
    </form>

    <x-filament::section>
        <x-slot name="heading">
            {{ count($issues) === 0 ? 'No open issues' : count($issues).' open issue(s)' }}
        </x-slot>
        <x-slot name="description">
            Last checked:
            {{ $lastRunAt ? \Illuminate\Support\Carbon::parse($lastRunAt)->timezone('Asia/Kolkata')->format('d M Y, H:i') . ' IST' : 'never' }}
        </x-slot>

        @if (count($issues) > 0)
            <div class="overflow-x-auto">
                <table class="w-full text-sm">
                    <thead>
                        <tr class="text-left text-gray-500 dark:text-gray-400">
                            <th class="py-2 pr-4">Match</th>
                            <th class="py-2 pr-4">Problem</th>
                            <th class="py-2 pr-4">Detail</th>
                            <th class="py-2"></th>
                        </tr>
                    </thead>
                    <tbody class="divide-y divide-gray-200 dark:divide-white/10">
                        @foreach ($issues as $i)
                            <tr wire:key="issue-{{ $i['match_id'] }}-{{ $i['kind'] }}-{{ $loop->index }}">
                                <td class="py-2 pr-4 align-top">
                                    <a class="text-primary-600 hover:underline" target="_blank"
                                       href="{{ route('site.gamehub.actionboard.match.scorecard', $i['match_id']) }}">
                                        #{{ $i['match_id'] }} {{ $i['title'] }}
                                    </a>
                                    <div class="text-xs text-gray-500">{{ $i['status'] ?? '' }}</div>
                                </td>
                                <td class="py-2 pr-4 align-top font-medium">{{ $kinds[$i['kind']] ?? $i['kind'] }}</td>
                                <td class="py-2 pr-4 align-top">{{ $i['detail'] }}</td>
                                <td class="py-2 align-top text-right">
                                    <x-filament::button size="xs" color="gray"
                                        wire:click="ignoreIssue({{ (int) $i['match_id'] }}, '{{ $i['kind'] }}')"
                                        wire:confirm="Hide this issue for match #{{ $i['match_id'] }} from the list for good?">
                                        Ignore
                                    </x-filament::button>
                                </td>
                            </tr>
                        @endforeach
                    </tbody>
                </table>
            </div>
        @endif
    </x-filament::section>
</x-filament-panels::page>
