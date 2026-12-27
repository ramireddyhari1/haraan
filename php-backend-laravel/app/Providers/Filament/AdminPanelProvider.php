<?php

namespace App\Providers\Filament;

use Filament\Http\Middleware\AuthenticateSession;
use Filament\Http\Middleware\DisableBladeIconComponents;
use Filament\Http\Middleware\DispatchServingFilamentEvent;
use BezhanSalleh\FilamentShield\FilamentShieldPlugin;
use App\Filament\Pages\Dashboard;
use App\Filament\Auth\ControlLogin;
use Filament\Navigation\NavigationGroup;
use Filament\Panel;
use Filament\PanelProvider;
use Filament\Support\Facades\FilamentView;
use Filament\View\PanelsRenderHook;
use Filament\Support\Colors\Color;
use Illuminate\Support\Facades\Blade;
use Illuminate\Cookie\Middleware\AddQueuedCookiesToResponse;
use Illuminate\Cookie\Middleware\EncryptCookies;
use Illuminate\Foundation\Http\Middleware\PreventRequestForgery;
use Illuminate\Routing\Middleware\SubstituteBindings;
use Illuminate\Session\Middleware\StartSession;
use Illuminate\View\Middleware\ShareErrorsFromSession;

class AdminPanelProvider extends PanelProvider
{
    public function register(): void
    {
        parent::register();

        // Light brand panel on the left of the
        // /control sign-in screen — the admin twin of the partner console's
        // PartnerLogin. Scoped to ControlLogin so the rest of the panel (and the
        // shared compiled theme) stay untouched.
        FilamentView::registerRenderHook(
            PanelsRenderHook::SIMPLE_LAYOUT_START,
            fn (): string => Blade::render('@include(\'filament.control.auth-brand\')'),
            scopes: ControlLogin::class,
        );
    }

    public function panel(Panel $panel): Panel
    {
        return $panel
            ->default()
            ->id('control')
            ->path('control')
            ->brandName('Haraan Control')
            ->brandLogo(asset('images/haraan-logo-960.png'))
            ->darkModeBrandLogo(asset('images/haraan-logo-white-960.png'))
            ->brandLogoHeight('1.875rem')
            ->favicon(asset('favicon-192.png'))
            // Inter across the whole panel — the single biggest lift from stock
            // Filament's system font. Compiled theme (viteTheme) carries the rest
            // of the design system so tables/forms/dashboard inherit it too.
            ->font('Inter')
            ->viteTheme('resources/css/filament/control/theme.css')
            ->login(ControlLogin::class)
            ->profile()
            ->multiFactorAuthentication([
                \Filament\Auth\MultiFactor\App\AppAuthentication::make()
                    ->recoverable()
                    ->brandName('Haraan Control'),
            ])
            ->colors([
                // Haraan blue (#2563EB = blue-600) — the one action colour across the
                // apps and the site. Indigo was the stock "generated UI" purple and
                // made every button on the console look off-brand. Green stays for
                // positive states only.
                'primary' => Color::Blue,
                'gray' => Color::Zinc,
                'info' => Color::Sky,
                'success' => Color::Emerald,
                'warning' => Color::Amber,
                'danger' => Color::Rose,
            ])
            // Linear / Stripe tier-based information architecture:
            // Core Operations (Events, Venues, Finance, Marketing) -> People & Directory ->
            // Workforce/HRMS -> Collapsed Platform & Security infrastructure.
            ->navigationGroups([
                NavigationGroup::make('Events')
                    ->icon('heroicon-o-ticket'),
                NavigationGroup::make('GameHub')
                    ->icon('heroicon-o-building-storefront'),
                NavigationGroup::make('ActionBoard Home')
                    ->icon('heroicon-o-photo'),
                NavigationGroup::make('Finance')
                    ->icon('heroicon-o-banknotes'),
                NavigationGroup::make('Marketing')
                    ->icon('heroicon-o-megaphone'),
                NavigationGroup::make('Rewards')
                    ->icon('heroicon-o-gift'),
                NavigationGroup::make('App Content')
                    ->icon('heroicon-o-rectangle-stack'),
                NavigationGroup::make('Support & Moderation')
                    ->icon('heroicon-o-chat-bubble-left-right'),
                NavigationGroup::make('People')
                    ->icon('heroicon-o-user-group'),
                NavigationGroup::make('Workforce & HR')
                    ->icon('heroicon-o-identification'),
                NavigationGroup::make('Platform')
                    ->icon('heroicon-o-adjustments-horizontal')
                    ->collapsed(),
                NavigationGroup::make('System')
                    ->icon('heroicon-o-shield-check')
                    ->collapsed(),
            ])
            // The top-bar search showed a "Ctrl K" hint that did nothing; bind it.
            ->globalSearchKeyBindings(['command+k', 'ctrl+k'])
            ->sidebarCollapsibleOnDesktop()
            ->sidebarWidth('18rem')
            ->collapsedSidebarWidth('4.5rem')
            ->discoverResources(in: app_path('Filament/Resources'), for: 'App\Filament\Resources')
            ->discoverClusters(in: app_path('Filament/Clusters'), for: 'App\Filament\Clusters')
            ->pages([
                Dashboard::class,
                \App\Filament\Pages\CommandCenter::class,
                \App\Filament\Pages\BrandingSettings::class,
                // Platform → Launch splash: which cinematic film the app opens on, and its lines.
                \App\Filament\Pages\LaunchSplashSettings::class,
                // Platform → ActionBoard tour: the first-run spotlight walkthrough in the app.
                \App\Filament\Pages\ActionBoardTourSettings::class,
                \App\Filament\Pages\Cities::class,
                \App\Filament\Pages\MessagingUsagePage::class,
                // Platform → Platform rules. Built and tested long before it was listed here,
                // which meant every rule on it ran on its default with no way to change it.
                // Its own canAccess() gates it per section (fees → finance, the rest → admin).
                \App\Filament\Pages\PlatformRulesPage::class,
                // Platform → Operations: the emergency switches (maintenance, pause bookings,
                // stop payments, AI off…). Built, enforced server-side and tested, but never
                // listed here — so no admin could reach a kill switch. Super admins only.
                \App\Filament\Pages\OperationsPage::class,
                // Platform → App updates: the in-app update sheet of the Haraan and Partner apps.
                \App\Filament\Pages\AppUpdatesPage::class,
                \App\Filament\Pages\ServerStatus::class,
                // People → Player avatars: face photos waiting for a hand-made avatar.
                \App\Filament\Pages\PlayerAvatarsPage::class,
                // Platform → Scoring health: the hourly replay of recent cricket matches that
                // lists scoring faults (7-ball overs, a wicket logged twice, board ≠ ball log).
                \App\Filament\Pages\ScoringHealthPage::class,
                \App\Filament\Pages\WhatsAppConnection::class,
                // ActionBoard Home → Feed rules: the `home_feed` rules beside the posts they govern.
                \App\Filament\Pages\HomeFeedRulesPage::class,
                // GameHub → Commentary rules: the `commentary` rules (switch, limits, reports).
                \App\Filament\Pages\CommentaryRulesPage::class,
                // Platform → Pulse desktop page: the `pulse_web` sections under the /gamehub grid.
                \App\Filament\Pages\PulseWebPage::class,
                // Platform → Ball tracking page: every word on haraan.app/ball-tracking.
                \App\Filament\Pages\BallTrackingWebPage::class,
                // Workforce & HR → Today: who's in, who's off, what's waiting on a manager.
                \App\Filament\Pages\WorkforceToday::class,
            ])
            ->widgets([
                \App\Filament\Widgets\ActiveUsersTrendWidget::class,
                \App\Filament\Widgets\ActiveUsersWidget::class,
                \App\Filament\Widgets\HaraanStatsWidget::class,
                \App\Filament\Widgets\LatestBookingsWidget::class,
                \App\Filament\Widgets\RevenueOverviewWidget::class,
            ])
            ->middleware([
                EncryptCookies::class,
                AddQueuedCookiesToResponse::class,
                StartSession::class,
                AuthenticateSession::class,
                ShareErrorsFromSession::class,
                PreventRequestForgery::class,
                SubstituteBindings::class,
                DisableBladeIconComponents::class,
                DispatchServingFilamentEvent::class,
            ])
            ->authMiddleware([
                // Same 403 as Filament's, but with a way out (see the middleware).
                \App\Http\Middleware\AuthenticateFilamentPanel::class,
            ])
            // Real-time refresh: subscribe the panel to the Reverb "content" channel so
            // dashboard widgets + live pages update in seconds when content changes. No-op
            // unless BROADCAST_CONNECTION=reverb (the partial guards itself).
            ->renderHook(
                PanelsRenderHook::HEAD_END,
                fn (): string => view('filament.realtime-head')->render(),
            )
            // Shared design system: one source of truth for the panel's custom
            // design tokens (--hrn-*) and reusable component classes (.hrn-*),
            // so custom pages/widgets stop redefining their own palettes inline.
            ->renderHook(
                PanelsRenderHook::HEAD_END,
                fn (): string => view('filament.theme')->render(),
            )
            // Premium visual theme for the Event create/edit wizard — scoped to those
            // two pages so it restyles the ticketing/authoring experience without
            // touching the rest of the panel. See the blade for the exact overrides.
            ->renderHook(
                PanelsRenderHook::HEAD_END,
                fn (): string => view('filament.forms.event-form-theme')->render(),
                scopes: [
                    \App\Filament\Resources\Events\Pages\CreateEvent::class,
                    \App\Filament\Resources\Events\Pages\EditEvent::class,
                ],
            )
            // Sidebar footer identity card (who + role + quiet sign-out), the
            // control twin of the partner console's account card. Fills the
            // previously-empty footer so the shell reads finished.
            ->renderHook(
                PanelsRenderHook::SIDEBAR_FOOTER,
                fn (): string => view('filament.account-card')->render(),
            )
            // Dashboard hero band: a time-aware greeting that leads the page (and
            // hides the redundant "Dashboard" H1), the control twin of the partner
            // console's launchpad. Scoped to the Dashboard page — Command Center
            // users are redirected away, so only limited staff (marketing/ops) see it.
            ->renderHook(
                PanelsRenderHook::PAGE_START,
                fn (): string => view('filament.dashboard-hero')->render(),
                scopes: Dashboard::class,
            )
            ->plugin(FilamentShieldPlugin::make());
    }
}
