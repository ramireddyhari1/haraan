<?php

declare(strict_types=1);

namespace App\Http\Controllers\Web;

use App\Http\Controllers\Controller;
use Illuminate\Http\JsonResponse;

/**
 * GET /.well-known/assetlinks.json — the Digital Asset Links statement that ties
 * haraan.app to the Android app.
 *
 * With this file in place and the app installed, every haraan.app path the app
 * claims in its manifest (events, GameHub, matches, player profiles, membership)
 * opens straight in the app. Without it — or on a phone with no Haraan installed —
 * the same link opens the website, so one shared link works for everybody.
 *
 * Fingerprints come from config/applinks.php, which reads ANDROID_APP_FINGERPRINTS
 * so the Play app-signing key can be set on the server without a code deploy.
 */
class AssetLinksController extends Controller
{
    public function __invoke(): JsonResponse
    {
        $statement = [[
            'relation' => ['delegate_permission/common.handle_all_urls'],
            'target'   => [
                'namespace'                => 'android_app',
                'package_name'             => (string) config('applinks.package'),
                'sha256_cert_fingerprints' => (array) config('applinks.fingerprints', []),
            ],
        ]];

        // Android's verifier re-fetches this periodically; an hour is long enough to
        // keep it off the hot path and short enough that adding a fingerprint on the
        // server takes effect the same day.
        return response()
            ->json($statement, 200, [], JSON_UNESCAPED_SLASHES)
            ->header('Cache-Control', 'public, max-age=3600');
    }
}
