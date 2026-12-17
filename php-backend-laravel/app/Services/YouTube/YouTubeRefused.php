<?php

declare(strict_types=1);

namespace App\Services\YouTube;

use Illuminate\Http\JsonResponse;
use RuntimeException;

/** Why connecting YouTube or going live was refused, in words the app shows as-is. */
final class YouTubeRefused extends RuntimeException
{
    public function __construct(string $message, public readonly string $reason, public readonly int $status)
    {
        parent::__construct($message);
    }

    public function render(): JsonResponse
    {
        return new JsonResponse(['error' => $this->getMessage(), 'code' => $this->reason], $this->status);
    }
}
