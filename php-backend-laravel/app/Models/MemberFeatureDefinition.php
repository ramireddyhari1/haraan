<?php

declare(strict_types=1);

namespace App\Models;

use Illuminate\Database\Eloquent\Model;

/**
 * Display copy for a member feature. The key and type are fixed by
 * App\Support\Membership\MemberFeature; /control edits only how it reads.
 *
 * @property string $key
 * @property string $name
 * @property string|null $description
 * @property string $type
 * @property string|null $unit
 * @property bool $is_visible
 * @property string|null $image_path  a real photo or app screenshot of the benefit (public disk)
 */
final class MemberFeatureDefinition extends Model
{
    use Concerns\BumpsContentCache;

    /** Polled screen whose cache a save drops (see ContentCache). */
    protected string $contentCacheDomain = 'config';

    protected $table = 'member_features';

    protected $fillable = ['key', 'name', 'description', 'type', 'unit', 'image_path', 'sort', 'is_visible'];

    protected $casts = [
        'sort' => 'integer',
        'is_visible' => 'boolean',
    ];

    /** Public URL of the benefit's picture, or null when none was uploaded. */
    public function imageUrl(): ?string
    {
        return filled($this->image_path) ? \Illuminate\Support\Facades\Storage::disk('public')->url($this->image_path) : null;
    }
}
