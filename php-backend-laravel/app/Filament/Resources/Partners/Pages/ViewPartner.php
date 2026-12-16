<?php

declare(strict_types=1);

namespace App\Filament\Resources\Partners\Pages;

use App\Filament\Resources\Partners\PartnerResource;
use App\Filament\Actions\ResetPasswordAction;
use App\Filament\Resources\AppUsers\Actions\UserActions;
use App\Filament\Resources\Partners\Actions\PartnerActions;
use App\Filament\Resources\Partners\Widgets\PartnerSummaryWidget;
use App\Filament\Resources\Partners\Widgets\PartnerRevenueChartWidget;
use Filament\Actions\Action;
use Filament\Actions\ActionGroup;
use Filament\Actions\EditAction;
use Filament\Resources\Pages\ViewRecord;

/**
 * Partner overview — the read-first profile that opens when an admin clicks a
 * partner's name. Shows who they are, what they run (events / venues via the
 * resource relation managers), and what they earn (header KPI + revenue chart).
 * "Edit" is demoted to a header action so the page leads with information.
 */
class ViewPartner extends ViewRecord
{
    protected static string $resource = PartnerResource::class;

    public function getTitle(): string
    {
        return (string) ($this->getRecord()->name ?: 'Partner');
    }

    /** One ruled summary; the earnings chart only when there are earnings to draw. */
    protected function getHeaderWidgets(): array
    {
        $earned = $this->getRecord()->parent_partner_id === null
            && app(\App\Services\PartnerSettlement::class)->collected((int) $this->getRecord()->id) > 0;

        return array_values(array_filter([
            PartnerSummaryWidget::class,
            $earned ? PartnerRevenueChartWidget::class : null,
        ]));
    }

    public function getHeaderWidgetsColumns(): int | array
    {
        return 1;
    }

    protected function getHeaderActions(): array
    {
        $id = fn (): int => (int) $this->getRecord()->id;
        $name = fn (): string => (string) $this->getRecord()->name;

        return [
            UserActions::reactivate(),
            EditAction::make()->label('Edit details'),

            ActionGroup::make([
                PartnerActions::message(),
                UserActions::whatsapp(),
            ])->label('Message')->icon('heroicon-m-chat-bubble-left-right')->color('gray')->button(),

            ActionGroup::make([
                PartnerActions::assignManager(),
                PartnerActions::signOutDesk(),
            ])->label('Team')->icon('heroicon-m-user-group')->color('gray')->button(),

            ActionGroup::make([
                ActionGroup::make([
                    UserActions::signOut(),
                    ResetPasswordAction::make(),
                ])->dropdown(false),
                ActionGroup::make([
                    UserActions::suspend(),
                ])->dropdown(false),
            ])->label('Account')->icon('heroicon-m-user')->color('gray')->button(),

            ActionGroup::make([
                Action::make('openPayouts')->label('Payout batches')->icon('heroicon-m-banknotes')
                    ->url(fn (): string => route('filament.control.finance.resources.payout-batches.index', ['tableFilters' => ['partner_id' => ['value' => $id()]]]))
                    ->openUrlInNewTab(),
                Action::make('openPayoutAccount')->label('Payout account')->icon('heroicon-m-building-library')
                    ->url(fn (): string => route('filament.control.finance.resources.partner-payout-accounts.index', ['tableSearch' => $name()]))
                    ->openUrlInNewTab(),
                Action::make('openPlan')->label('Plan')->icon('heroicon-m-star')
                    ->url(fn (): string => route('filament.control.resources.partner-subscriptions.index', ['tableSearch' => $name()]))
                    ->openUrlInNewTab(),
                Action::make('openSupport')->label('Support chats')->icon('heroicon-m-chat-bubble-left-right')
                    ->url(fn (): string => route('filament.control.resources.support-threads.index', ['tableFilters' => ['user_id' => ['value' => $id()]]]))
                    ->openUrlInNewTab(),
            ])->label('Open in')->icon('heroicon-m-arrow-top-right-on-square')->color('gray')->button(),
        ];
    }
}
