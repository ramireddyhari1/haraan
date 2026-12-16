<?php

namespace App\Filament\Resources\SupportThreads\Schemas;

use Illuminate\Database\Eloquent\Model;

use Filament\Forms\Components\Select;
use Filament\Forms\Components\TextInput;
use Filament\Schemas\Components\Section;
use Filament\Schemas\Components\View;
use Filament\Schemas\Schema;

class SupportThreadForm
{
    public static function configure(Schema $schema): Schema
    {
        return $schema
            ->columns(1)
            ->components([
                // Who the agent is talking to — read-only, shown above the fields.
                View::make('filament.resources.support-threads.user-card'),
                Section::make('Details')
                    ->compact()
                    ->extraAttributes(['class' => 'stc-details'])
                    ->schema([
                        // Each field saves the moment it changes — no separate Save button.
                        Select::make('status')
                            ->required()
                            ->native(false)
                            ->selectablePlaceholder(false)
                            ->options([
                                'open'    => 'Open — waiting on us',
                                'pending' => 'Waiting on them',
                                'closed'  => 'Closed',
                            ])
                            ->live()
                            ->afterStateUpdated(fn (?string $state, ?Model $record) => self::saveField($record, 'status', $state)),
                        // Assign to any control-panel user (worker/co-admin) who will handle it.
                        Select::make('assigned_to')
                            ->label('Assigned to')
                            ->relationship('assignee', 'name')
                            ->searchable()
                            ->preload()
                            ->placeholder('Nobody')
                            ->live()
                            ->afterStateUpdated(fn ($state, ?Model $record) => self::saveField($record, 'assigned_to', filled($state) ? (int) $state : null)),
                        // Users pick this in the app, but they guess wrong often — the
                        // team can reclassify so topic analytics stay honest.
                        Select::make('category_id')
                            ->label('Topic')
                            ->relationship('category', 'label')
                            ->searchable()
                            ->preload()
                            ->placeholder('No topic')
                            ->live()
                            ->afterStateUpdated(fn ($state, ?Model $record) => self::saveField($record, 'category_id', filled($state) ? (int) $state : null)),
                        TextInput::make('subject')
                            ->label('Subject (only staff see this)')
                            ->maxLength(255)
                            ->live(onBlur: true)
                            ->afterStateUpdated(fn (?string $state, ?Model $record) => self::saveField($record, 'subject', filled($state) ? trim($state) : null)),
                    ]),
            ]);
    }

    /** Save one field straight away and note it in the admin log. */
    private static function saveField(?Model $record, string $field, mixed $value): void
    {
        if (! $record instanceof \App\Models\SupportThread) {
            return;
        }
        $from = $record->getAttribute($field);
        if ($from == $value) {
            return;
        }
        $record->forceFill([$field => $value])->save();
        if ($field !== 'subject') {
            \App\Models\AdminAction::log('support.'.$field.'_changed', ['from' => $from, 'to' => $value], $record);
        }
        \Filament\Notifications\Notification::make()->title('Saved')->success()->duration(1500)->send();
    }
}
