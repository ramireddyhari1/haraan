<?php

declare(strict_types=1);

use App\Models\HomeBlock;
use Illuminate\Database\Migrations\Migration;

/**
 * Two Pulse sections under Popular venues, editable in /control → App Content → Home
 * layout: a tile panel (organiser tools) and a promo cards rail. Only added when the
 * type isn't there yet, so a rerun never duplicates or overwrites admin edits.
 */
return new class extends Migration
{
    public function up(): void
    {
        // Content, not schema: test databases start with no home blocks.
        if (app()->runningUnitTests()) {
            return;
        }

        $after = (int) (HomeBlock::where('type', 'venues')->max('sort_order') ?? 6);

        if (! HomeBlock::where('type', 'tile_group')->exists()) {
            HomeBlock::create([
                'type' => 'tile_group',
                'title' => 'Run it on Haraan',
                'sort_order' => $after + 1,
                'is_active' => true,
                'config' => [
                    'color' => '#0F8A4E',
                    'hero_text' => 'Run it on Haraan',
                    'items' => [
                        ['title' => 'Host a tournament', 'subtitle' => 'Fixtures, live scores and a winner', 'action' => 'create_tournament'],
                        ['title' => 'Score your match', 'subtitle' => 'Ball by ball, friends follow live', 'action' => 'create_match'],
                        ['title' => 'List your venue', 'subtitle' => 'Get booked by players near you', 'action' => 'url', 'url' => 'https://haraan.app/become-a-partner'],
                    ],
                ],
            ]);
        }

        if (! HomeBlock::where('type', 'promo_cards')->exists()) {
            HomeBlock::create([
                'type' => 'promo_cards',
                'title' => 'More from Haraan',
                'sort_order' => $after + 2,
                'is_active' => true,
                'config' => [
                    'items' => [
                        ['title' => 'Own a turf? Fill your empty slots.', 'cta' => 'List your venue', 'action' => 'url', 'url' => 'https://haraan.app/become-a-partner'],
                        ['title' => 'Tell us what to build next.', 'cta' => 'Send feedback', 'action' => 'support'],
                        ['title' => 'Bring your squad to Haraan.', 'cta' => 'Invite on WhatsApp', 'action' => 'invite'],
                        ['title' => 'Gear for your next game.', 'cta' => 'Shop the Store', 'action' => 'store'],
                    ],
                ],
            ]);
        }
    }

    public function down(): void
    {
        HomeBlock::whereIn('type', ['tile_group', 'promo_cards'])->delete();
    }
};
