<?php

declare(strict_types=1);

namespace Tests\Feature;

use App\Filament\Resources\Events\Schemas\EventForm;
use App\Models\Event;
use App\Models\User;
use App\Support\BusinessClock;
use Illuminate\Foundation\Testing\RefreshDatabase;
use Illuminate\Support\Carbon;
use Tests\TestCase;

/**
 * "Bookings open on" in /control: an event can be listed now while every tier stays off
 * sale until a set moment (e.g. 1 Jan 2027, 00:00 IST). The page must say when it opens,
 * not "Sales closed", and nothing may be bookable before then.
 */
class EventBookingsOpenOnTest extends TestCase
{
    use RefreshDatabase;

    protected function tearDown(): void
    {
        Carbon::setTestNow();
        parent::tearDown();
    }

    private function atIst(string $local): void
    {
        Carbon::setTestNow(Carbon::parse($local, BusinessClock::zone())->utc());
    }

    private function event(): Event
    {
        $host = User::create(['name' => 'Host', 'email' => 'host@example.test', 'password' => bcrypt('x'), 'role' => 'PARTNER', 'status' => 'active']);

        $event = Event::create([
            'partner_id' => $host->id, 'title' => 'Opens Later Show', 'category' => 'Music',
            'location' => 'Palace Ground', 'venue' => 'Palace Ground', 'city' => 'Bengaluru',
            'date' => '2027-02-06', 'time' => '10:00 AM', 'price' => 0,
            'total_slots' => 100, 'available_slots' => 100, 'images' => [], 'status' => 'published',
        ]);
        $event->ticketTypes()->create(['name' => 'GA', 'kind' => 'standard', 'price' => 299, 'capacity' => 50, 'sort' => 0]);
        $event->ticketTypes()->create(['name' => 'VIP', 'kind' => 'standard', 'price' => 999, 'capacity' => 50, 'sort' => 1]);

        return $event;
    }

    public function test_tiers_stay_off_sale_until_the_opening_moment(): void
    {
        $this->atIst('2026-12-02 12:00:00');
        $event = $this->event();

        // What the DateTimePicker dehydrates: 1 Jan 00:00 IST as a UTC string.
        EventForm::applyBookingsOpen($event, Carbon::parse('2027-01-01 00:00', BusinessClock::zone())->utc()->toDateTimeString());

        $event = $event->fresh('ticketTypes');
        $this->assertCount(0, $event->saleableTicketTypes());
        $this->assertSame('2027-01-01 00:00', $event->salesOpenAt()->format('Y-m-d H:i'));
        $this->assertNotNull(EventForm::bookingsOpenFromEvent($event));

        $this->atIst('2026-12-31 23:59:00');
        $this->assertCount(0, $event->fresh('ticketTypes')->saleableTicketTypes());

        $this->atIst('2027-01-01 00:00:00');
        $fresh = $event->fresh('ticketTypes');
        $this->assertCount(2, $fresh->saleableTicketTypes());
        $this->assertNull($fresh->salesOpenAt());
    }

    public function test_clearing_the_date_puts_tickets_on_sale(): void
    {
        $this->atIst('2026-12-02 12:00:00');
        $event = $this->event();
        EventForm::applyBookingsOpen($event, Carbon::parse('2027-01-01 00:00', BusinessClock::zone())->utc());
        EventForm::applyBookingsOpen($event, null);

        $this->assertCount(2, $event->fresh('ticketTypes')->saleableTicketTypes());
        $this->assertNull(EventForm::bookingsOpenFromEvent($event));
    }

    public function test_the_event_page_says_when_tickets_open_and_offers_no_ticket_input(): void
    {
        $this->atIst('2026-12-02 12:00:00');
        $event = $this->event();
        EventForm::applyBookingsOpen($event, Carbon::parse('2027-01-01 00:00', BusinessClock::zone())->utc());

        $html = $this->followingRedirects()->get("/events/{$event->id}")->assertOk()->getContent();

        $this->assertStringContainsString('Opens 1 Jan', $html);
        $this->assertStringContainsString('Tickets go on sale Fri, 1 Jan 2027', $html);
        $this->assertStringNotContainsString('name="qty[', $html);
    }

    public function test_a_tierless_order_cannot_jump_the_opening(): void
    {
        $this->atIst('2026-12-02 12:00:00');
        $event = $this->event();
        EventForm::applyBookingsOpen($event, Carbon::parse('2027-01-01 00:00', BusinessClock::zone())->utc());
        $buyer = User::create(['name' => 'Buyer', 'email' => 'buyer@example.test', 'password' => bcrypt('x'), 'role' => 'USER', 'status' => 'active']);

        // What an app that hid the unopened tiers sent: one flat line, no tier.
        try {
            app(\App\Services\BookingService::class)->createOrder($buyer, $event->id, [['ticketTypeId' => null, 'quantity' => 1]]);
            $this->fail('A tier-less order on a tiered event must be refused.');
        } catch (\Symfony\Component\HttpKernel\Exception\ConflictHttpException $e) {
            $this->assertStringContainsString('Tickets go on sale Fri, 1 Jan 2027', $e->getMessage());
        }
        $this->assertSame(0, $event->bookings()->count());
    }

    public function test_the_api_reports_the_opening_time(): void
    {
        $this->atIst('2026-12-02 12:00:00');
        $event = $this->event();
        EventForm::applyBookingsOpen($event, Carbon::parse('2027-01-01 00:00', BusinessClock::zone())->utc());

        $this->getJson("/api/events/{$event->id}")
            ->assertOk()
            ->assertJsonPath('data.salesOpenAt', '2027-01-01T00:00:00+05:30');
    }
}
