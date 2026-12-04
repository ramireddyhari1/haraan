<?php

declare(strict_types=1);

namespace Tests\Unit;

use App\Support\GooglePhoto;
use PHPUnit\Framework\TestCase;

class GooglePhotoTest extends TestCase
{
    public function test_a_96px_google_picture_becomes_400px(): void
    {
        $this->assertSame(
            'https://lh3.googleusercontent.com/a/ACg8ocK=s400-c',
            GooglePhoto::sized('https://lh3.googleusercontent.com/a/ACg8ocK=s96-c'),
        );
        $this->assertSame(
            'https://lh3.googleusercontent.com/a/ACg8ocK=s1200-c',
            GooglePhoto::sized('https://lh3.googleusercontent.com/a/ACg8ocK=s96', 1200),
        );
    }

    public function test_a_google_picture_without_a_size_gets_one(): void
    {
        $this->assertSame(
            'https://lh3.googleusercontent.com/a/ACg8ocK=s400-c',
            GooglePhoto::sized('https://lh3.googleusercontent.com/a/ACg8ocK'),
        );
    }

    public function test_other_photos_are_left_alone(): void
    {
        $this->assertSame('/storage/avatars/x.jpg', GooglePhoto::sized('/storage/avatars/x.jpg'));
        $this->assertSame('https://cdn.example.com/a=s96-c', GooglePhoto::sized('https://cdn.example.com/a=s96-c'));
        $this->assertNull(GooglePhoto::sized(''));
        $this->assertNull(GooglePhoto::sized(null));
    }
}
