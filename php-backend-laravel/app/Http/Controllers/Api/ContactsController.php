<?php

namespace App\Http\Controllers\Api;

use App\Http\Controllers\Controller;
use App\Models\User;
use App\Services\FriendsPlaying;
use Illuminate\Http\JsonResponse;
use Illuminate\Http\Request;

/**
 * Contacts on Haraan — the opt-in half of "your people are playing".
 *
 * The app sends SHA-256 hashes of its contacts' phone numbers (last 10 digits) and gets back
 * which of them are players. Nothing is stored: no address book, no hash list, not even the
 * fact that a lookup happened. The names the user saved stay on their phone.
 */
class ContactsController extends Controller
{
    /** One phone book's worth; bigger books are sent in pages by the app. */
    private const MAX_HASHES = 3000;

    public function match(Request $request, FriendsPlaying $friends): JsonResponse
    {
        $viewer = $request->attributes->get('auth_user');
        if (! $viewer instanceof User || $viewer->is_guest) {
            return response()->json(['message' => 'Sign in to find your contacts.'], 401);
        }

        $data = $request->validate([
            'hashes'   => ['required', 'array', 'max:'.self::MAX_HASHES],
            'hashes.*' => ['string', 'regex:/^[a-f0-9]{64}$/'],
        ]);

        return response()->json(['data' => $friends->matchContacts($viewer, $data['hashes'])]);
    }

    /** Has this account already answered the contacts ask? One answer per account, ever. */
    public function asked(Request $request): JsonResponse
    {
        $viewer = $request->attributes->get('auth_user');
        if (! $viewer instanceof User || $viewer->is_guest) {
            return response()->json(['message' => 'Sign in first.'], 401);
        }

        return response()->json(['asked' => $viewer->contacts_asked_at !== null]);
    }

    /** The player answered the ask (Allow or Not now): never ask this account again. */
    public function markAsked(Request $request): JsonResponse
    {
        $viewer = $request->attributes->get('auth_user');
        if (! $viewer instanceof User || $viewer->is_guest) {
            return response()->json(['message' => 'Sign in first.'], 401);
        }
        if ($viewer->contacts_asked_at === null) {
            $viewer->forceFill(['contacts_asked_at' => now()])->save();
        }

        return response()->json(['asked' => true]);
    }

    /** The account's contact players — the same list on every phone it signs in on. */
    public function players(Request $request, FriendsPlaying $friends): JsonResponse
    {
        $viewer = $request->attributes->get('auth_user');
        if (! $viewer instanceof User || $viewer->is_guest) {
            return response()->json(['message' => 'Sign in first.'], 401);
        }

        return response()->json(['data' => $friends->contactPlayers($viewer)]);
    }

    /** Save the account's contact players after a phone-book match: player ids only. */
    public function savePlayers(Request $request, FriendsPlaying $friends): JsonResponse
    {
        $viewer = $request->attributes->get('auth_user');
        if (! $viewer instanceof User || $viewer->is_guest) {
            return response()->json(['message' => 'Sign in first.'], 401);
        }
        $data = $request->validate([
            'player_ids'   => ['present', 'array', 'max:'.self::MAX_HASHES],
            'player_ids.*' => ['string', 'max:32'],
        ]);

        return response()->json(['saved' => $friends->saveContactPlayers($viewer, $data['player_ids'])]);
    }
}
