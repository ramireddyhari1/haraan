<?php

use Illuminate\Database\Migrations\Migration;
use Illuminate\Database\Schema\Blueprint;
use Illuminate\Support\Facades\Schema;

/**
 * YouTube Live — a scorer streams the match to their OWN YouTube channel.
 *
 * The video never touches Haraan: phone → YouTube over RTMPS. These tables are the record of
 * which channel a player connected, and of each broadcast Haraan created on it for a match.
 *
 * `youtube_connections.refresh_token` is the long-lived grant that lets the server create and
 * end broadcasts on the player's channel; it is stored encrypted (Eloquent `encrypted` cast) and
 * revoked at Google when the player disconnects. The stream key is encrypted too: anyone holding
 * it can broadcast onto that channel.
 */
return new class extends Migration
{
    public function up(): void
    {
        Schema::create('youtube_connections', function (Blueprint $table): void {
            $table->id();
            $table->foreignId('user_id')->unique()->constrained()->cascadeOnDelete();
            $table->string('channel_id', 64);
            $table->string('channel_title', 200)->nullable();
            $table->string('channel_thumbnail', 500)->nullable();
            $table->text('refresh_token');
            // Null = not checked yet. False = YouTube says live streaming isn't turned on for
            // the channel (new channels wait 24 h after turning it on).
            $table->boolean('live_enabled')->nullable();
            $table->timestamp('live_checked_at')->nullable();
            $table->timestamp('connected_at');
            // Google refused the refresh token (the player removed Haraan's access in their
            // Google account). The row stays so the app can say "reconnect", not "connect".
            $table->timestamp('revoked_at')->nullable();
            $table->timestamps();

            $table->index('channel_id');
        });

        Schema::create('match_streams', function (Blueprint $table): void {
            $table->id();
            $table->foreignId('match_id')->constrained('live_matches')->cascadeOnDelete();
            $table->foreignId('user_id')->constrained()->cascadeOnDelete();
            $table->string('source', 8)->default('phone'); // phone | obs
            $table->string('broadcast_id', 64)->nullable();
            $table->string('stream_id', 128)->nullable();
            // The broadcast id IS the video id on YouTube; kept apart so a future re-bind can
            // differ without a schema change.
            $table->string('video_id', 64)->nullable();
            $table->string('privacy', 12)->default('public');
            $table->text('ingest_url')->nullable();
            $table->text('stream_key')->nullable();
            // created → live (the phone reported the RTMP connection up) → ended | failed
            $table->string('status', 12)->default('created');
            $table->timestamp('started_at')->nullable();
            $table->timestamp('last_heartbeat_at')->nullable();
            $table->timestamp('ended_at')->nullable();
            // streamer | match_finished | stale | restarted | switched_off | admin | youtube
            $table->string('ended_reason', 24)->nullable();
            $table->string('last_error', 300)->nullable();
            $table->timestamps();

            $table->index(['match_id', 'ended_at']);
            $table->index('ended_at');
        });

        // YouTube Data API quota, per Pacific-time day (that is when Google resets it).
        Schema::create('youtube_quota_days', function (Blueprint $table): void {
            $table->date('day')->primary();
            $table->unsignedInteger('units')->default(0);
            $table->timestamps();
        });
    }

    public function down(): void
    {
        Schema::dropIfExists('youtube_quota_days');
        Schema::dropIfExists('match_streams');
        Schema::dropIfExists('youtube_connections');
    }
};
