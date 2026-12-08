<?php

declare(strict_types=1);

/*
|--------------------------------------------------------------------------
| Android App Links
|--------------------------------------------------------------------------
|
| Served at https://haraan.app/.well-known/assetlinks.json. Android fetches this
| file when the app is installed (and again periodically) and, if the certificate
| that signed the installed app is listed here, every haraan.app URL the app
| claims in its manifest opens IN THE APP instead of the browser — no "Open with"
| dialog, no tap-through. Anything not listed falls back to the website, which is
| exactly what we want for /control, /partner and the legal pages.
|
| One fingerprint per signing certificate, uppercase hex, colon-separated:
|
|   - The Play app-signing key. THE important one: every install from Play is
|     signed with it, not with our upload key. Copy it from Play Console →
|     Test and release → Setup → App signing. Already listed below; ANDROID_APP_FINGERPRINTS
|     (comma-separated) adds more on the server without a code deploy — a reset upload
|     key, a second app — rather than replacing these.
|   - The upload key (below): what a locally built release APK is signed with, so
|     sideloaded builds verify too.
|   - The machine's debug key: so a build straight from Android Studio verifies.
|
| A wrong or missing fingerprint is not fatal — verification simply fails and the
| link opens on the website, the same as before the app existed.
*/

return [

    'package' => env('ANDROID_APP_PACKAGE', 'com.haraan.app'),

    'fingerprints' => array_values(array_filter(array_map(
        static fn (string $fp): string => strtoupper(trim($fp)),
        array_merge(
            // Play app-signing key(s) — set on the server, not committed.
            explode(',', (string) env('ANDROID_APP_FINGERPRINTS', '')),
            [
                // Play app-signing key, from Play Console's own Digital Asset Links block
                // (App signing → com.haraan.app). What every Play install is signed with,
                // so this is the one that makes shared links open in the app for real users.
                '01:BE:24:B0:D9:3D:9F:F3:CA:50:48:6F:9B:E0:F6:84:1F:9B:CB:40:D5:D3:5B:53:E8:3F:85:8D:29:CE:54:91',
                // Upload key (android-app/app/haraan-release.jks, alias "haraan").
                '81:A5:E6:EA:A4:D5:31:48:4D:96:0A:B5:53:BE:5F:C0:45:51:67:19:A7:95:DC:46:32:C0:67:1D:18:9E:B3:A4',
                // Debug key (~/.android/debug.keystore) — dev phones only.
                'D1:8E:7C:16:9E:C4:A3:D9:BC:17:16:62:07:84:67:4D:93:B2:0A:F2:B3:60:C3:F7:70:C6:BC:A2:3C:81:94:65',
            ],
        ),
    ))),

];
