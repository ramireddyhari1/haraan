<?php

declare(strict_types=1);

namespace App\Filament\Pages;

use App\Models\AdminAction;
use App\Models\AvatarRequest;
use App\Models\User;
use App\Services\AvatarCutout;
use App\Services\AvatarRequests;
use App\Services\PlayerAvatarMaker;
use BackedEnum;
use Filament\Actions\Action;
use Filament\Forms\Components\FileUpload;
use Filament\Forms\Components\Select;
use Filament\Forms\Components\Textarea;
use Filament\Notifications\Notification;
use Filament\Pages\Page;
use Filament\Schemas\Components\Utilities\Get;
use Illuminate\Database\Eloquent\Builder;
use Illuminate\Support\Facades\Storage;
use Livewire\Features\SupportFileUploads\TemporaryUploadedFile;

/**
 * People → Player avatars: the worklist for avatars made by hand. Each waiting player shows
 * their checked face photo and the prompt; the finished picture is uploaded here, which puts
 * it on their profile and tells them it arrived.
 */
class PlayerAvatarsPage extends Page
{
    /** Smaller than this looks soft on the profile header. */
    private const MIN_SIDE = 512;

    private const PER_PAGE = 20;

    protected string $view = 'filament.pages.player-avatars';

    protected static string|BackedEnum|null $navigationIcon = 'heroicon-o-user-circle';

    protected static string|\UnitEnum|null $navigationGroup = 'People';

    protected static ?string $title = 'Player avatars';

    protected static ?string $slug = 'player-avatars';

    public string $tab = 'waiting';

    public int $shown = self::PER_PAGE;

    /** Face photos: the same people who manage app users, nobody else. */
    public static function canAccess(): bool
    {
        $user = auth()->user();

        return $user !== null && ($user->isSuperAdmin() || $user->hasRoleEither(['OPS']));
    }

    public static function getNavigationBadge(): ?string
    {
        $n = self::waiting()->count();

        return $n > 0 ? (string) $n : null;
    }

    public static function getNavigationBadgeColor(): ?string
    {
        return 'warning';
    }

    private static function waiting(): Builder
    {
        return AvatarRequest::query()->where('status', AvatarRequest::WAITING);
    }

    public function setTab(string $tab): void
    {
        $this->tab = $tab === 'finished' ? 'finished' : 'waiting';
        $this->shown = self::PER_PAGE;
    }

    public function more(): void
    {
        $this->shown += self::PER_PAGE;
    }

    public function uploadAvatarAction(): Action
    {
        return Action::make('uploadAvatar')
            ->label('Upload avatar')
            ->icon('heroicon-m-arrow-up-tray')
            ->modalHeading(fn (array $arguments): string => 'Avatar for ' . $this->nameFor($arguments))
            ->modalDescription('It goes on their profile at once and they get a notification. A picture that isn’t square is cut to one, keeping the head.')
            ->modalSubmitActionLabel('Save and notify player')
            ->modalWidth('md')
            ->schema([
                FileUpload::make('picture')
                    ->label('Finished avatar')
                    ->image()
                    ->acceptedFileTypes(['image/jpeg', 'image/png', 'image/webp'])
                    ->maxSize(12288)
                    ->storeFiles(false)
                    ->required(),
            ])
            ->action(function (array $data, array $arguments, Action $action): void {
                $request = $this->open($arguments);
                $file = $data['picture'] ?? null;
                if ($request === null || ! $file instanceof TemporaryUploadedFile) {
                    return;
                }
                $bytes = (string) $file->get();
                $size = @getimagesizefromstring($bytes);
                if (! $size || min($size[0], $size[1]) < self::MIN_SIDE) {
                    Notification::make()->danger()->title($size ? 'That picture is too small' : 'That picture can’t be read')
                        ->body('Use a JPG, PNG or WebP at least ' . self::MIN_SIDE . ' pixels wide and tall.')->send();
                    $action->halt();
                }

                $user = $request->user;
                app(PlayerAvatarMaker::class)->setAsIs($user, $bytes, (string) $size['mime']);
                AdminAction::log('user.avatar_set', ['as_is' => true, 'request' => $request->id], $user);

                Notification::make()->success()->title('Avatar saved')->body($this->nameFor($arguments) . ' has been notified.')->send();
                if (! AvatarCutout::hasFlatBackground($user->player_avatar)) {
                    Notification::make()->warning()->persistent()->title('The background isn’t one flat colour')
                        ->body('It will show as a box on the leaderboard and live screens. Make the picture again on a plain background and replace it from the player’s page.')->send();
                }
            });
    }

    public function askAgainAction(): Action
    {
        return Action::make('askAgain')
            ->label('Ask for another photo')
            ->color('gray')
            ->modalHeading(fn (array $arguments): string => 'Ask ' . $this->nameFor($arguments) . ' for another photo?')
            ->modalDescription('This photo is deleted. They get a notification with the reason and can send a new one from their profile.')
            ->modalSubmitActionLabel('Ask for another photo')
            ->modalWidth('md')
            ->schema(self::problemFields())
            ->action(function (array $data, array $arguments): void {
                $request = $this->open($arguments);
                if ($request === null) {
                    return;
                }
                $name = $this->nameFor($arguments);
                app(AvatarRequests::class)->reject($request, self::problemSentence($data));
                AdminAction::log('user.avatar_photo_rejected', ['problem' => $data['problem'], 'request' => $request->id], $request->user);
                Notification::make()->success()->title("{$name} has been asked for another photo")->send();
            });
    }

    /** The reason picker, shared with the player's own page in App users. */
    public static function problemFields(): array
    {
        return [
            Select::make('problem')
                ->label('What’s wrong with it')
                ->options(array_map(fn (array $p): string => $p[0], AvatarRequest::PROBLEMS) + ['other' => 'Something else'])
                ->native(false)
                ->live()
                ->required(),
            Textarea::make('message')
                ->label('Message to the player')
                ->rows(3)
                ->maxLength(200)
                ->visible(fn (Get $get): bool => $get('problem') === 'other')
                ->required(fn (Get $get): bool => $get('problem') === 'other'),
        ];
    }

    /** What the player reads for the reason picked. */
    public static function problemSentence(array $data): string
    {
        return AvatarRequest::PROBLEMS[$data['problem'] ?? ''][1] ?? trim((string) ($data['message'] ?? ''));
    }

    public function swapPhotoAction(): Action
    {
        return Action::make('swapPhoto')
            ->label('Use a different photo')
            ->icon('heroicon-m-photo')
            ->modalHeading(fn (array $arguments): string => 'A different photo of ' . $this->nameFor($arguments))
            ->modalDescription('For a better photo they sent you another way. It replaces the one here; the player isn’t notified.')
            ->modalSubmitActionLabel('Use this photo')
            ->modalWidth('md')
            ->schema([
                FileUpload::make('picture')->label('Photo')->image()
                    ->acceptedFileTypes(['image/jpeg', 'image/png', 'image/webp'])->maxSize(12288)->storeFiles(false)->required(),
            ])
            ->action(function (array $data, array $arguments): void {
                $request = $this->open($arguments);
                $file = $data['picture'] ?? null;
                if ($request !== null && $file instanceof TemporaryUploadedFile) {
                    $this->swap($request, (string) $file->get(), (string) $file->getMimeType());
                }
            });
    }

    public function useProfilePhotoAction(): Action
    {
        return Action::make('useProfilePhoto')
            ->label('Use their profile photo')
            ->icon('heroicon-m-user')
            ->requiresConfirmation()
            ->modalDescription('Their profile photo replaces the photo here. The player isn’t notified.')
            ->action(function (array $arguments): void {
                $request = $this->open($arguments);
                $path = substr((string) $request?->user->avatar, strlen('/storage/'));
                if ($request === null) {
                    return;
                }
                if (! str_starts_with((string) $request->user->avatar, '/storage/') || ! Storage::disk('public')->exists($path)) {
                    Notification::make()->warning()->title('They have no uploaded profile photo')->send();

                    return;
                }
                $this->swap($request, (string) Storage::disk('public')->get($path), (string) (Storage::disk('public')->mimeType($path) ?: 'image/jpeg'));
            });
    }

    public function removeAction(): Action
    {
        return Action::make('remove')
            ->label('Remove, don’t notify')
            ->icon('heroicon-m-trash')
            ->color('danger')
            ->requiresConfirmation()
            ->modalHeading('Remove this photo?')
            ->modalDescription('For junk or prank photos. The photo is deleted and the player isn’t notified. They can still send another.')
            ->modalSubmitActionLabel('Remove')
            ->action(function (array $arguments): void {
                $request = $this->open($arguments);
                if ($request === null) {
                    return;
                }
                app(AvatarRequests::class)->remove($request);
                AdminAction::log('user.avatar_photo_removed', ['request' => $request->id], $request->user);
                Notification::make()->success()->title('Photo removed')->send();
            });
    }

    public function remind(int $id): void
    {
        $request = AvatarRequest::query()->with('user')->find($id);
        $sent = $request !== null && app(AvatarRequests::class)->remind($request);
        $sent
            ? Notification::make()->success()->title('Reminder sent')->send()
            : Notification::make()->warning()->title('Not sent')->body('They were reminded in the last day, or have already sent a photo.')->send();
    }

    private function swap(AvatarRequest $request, string $bytes, string $mime): void
    {
        app(AvatarRequests::class)->swapPhoto($request, $bytes, $mime);
        AdminAction::log('user.avatar_photo_swapped', ['request' => $request->id], $request->user);
        Notification::make()->success()->title('Photo replaced')->send();
    }

    /** The waiting request a button was pressed on, or null (with a note) if someone got there first. */
    private function open(array $arguments): ?AvatarRequest
    {
        $request = self::waiting()->with('user')->find((int) ($arguments['request'] ?? 0));
        if ($request?->user instanceof User) {
            return $request;
        }
        Notification::make()->warning()->title('This one is already finished')->send();

        return null;
    }

    private function nameFor(array $arguments): string
    {
        $user = AvatarRequest::query()->with('user')->find((int) ($arguments['request'] ?? 0))?->user;

        return trim((string) $user?->name) ?: 'this player';
    }

    protected function getHeaderActions(): array
    {
        return [
            Action::make('rules')
                ->label('Prompt and rules')
                ->icon('heroicon-m-adjustments-horizontal')
                ->color('gray')
                ->visible(fn (): bool => PlatformRulesPage::canAccess())
                ->url(fn (): string => PlatformRulesPage::getUrl()),
        ];
    }

    public function getViewData(): array
    {
        $maker = app(PlayerAvatarMaker::class);
        $waitingCount = self::waiting()->count();
        $finished = AvatarRequest::query()->whereIn('status', [AvatarRequest::DONE, AvatarRequest::REJECTED, AvatarRequest::REMOVED]);
        $rows = $this->tab === 'waiting'
            ? self::waiting()->with('user')->oldest('id')->limit($this->shown)->get()
            : (clone $finished)->with(['user', 'handler'])->latest('handled_at')->limit($this->shown)->get();

        return [
            'rows' => $rows,
            'waitingCount' => $waitingCount,
            'remaining' => max(0, ($this->tab === 'waiting' ? $waitingCount : $finished->count()) - $rows->count()),
            'prompts' => $this->tab === 'waiting'
                ? $rows->mapWithKeys(fn (AvatarRequest $r): array => [$r->id => $r->user ? $maker->promptFor($r->user) : ''])->all()
                : [],
            'withLogo' => $maker->withLogo(),
            'byHand' => $maker->byHand(),
        ];
    }
}
