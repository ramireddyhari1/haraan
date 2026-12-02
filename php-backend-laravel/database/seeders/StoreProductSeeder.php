<?php

namespace Database\Seeders;

use App\Models\StoreProduct;
use Illuminate\Database\Seeder;

/**
 * First set of Store products — real Amazon.in listings (picked 2026-12-02: non-sponsored,
 * well reviewed). Safe to re-run: rows are matched on the Amazon link and never duplicated,
 * and a product edited or switched off in /control is left as it is.
 * No prices: Amazon Associates forbids showing prices that don't come live from its API.
 */
class StoreProductSeeder extends Seeder
{
    public function run(): void
    {
        $img = static fn (string $id): string => "https://m.media-amazon.com/images/I/{$id}._SL600_.jpg";

        $rows = [
            ['B081VFK52B', 'SG Scorer Classic Kashmir Willow Bat', 'SG', '617TzIRni7L', 'bats', 'cricket', null],
            ['B09D3Q4WZF', 'SS Vintage Bolt Kashmir Willow Bat', 'SS', '71DFREX3jWL', 'bats', 'cricket', null],
            ['B09CV7PW14', 'SG Shield 20 Leather Cricket Ball', 'SG', '71K9p0st-ZL', 'balls', 'cricket', null],
            ['B00ICCYF0E', 'Nivia Storm Football, Size 5', 'Nivia', '61RpRYFb2wL', 'balls', 'football', 'Popular'],
            ['B01IEVIVAC', 'Yonex Mavis 200i Nylon Shuttlecocks', 'Yonex', '71XJ3j9NhaL', 'balls', 'badminton', 'Popular'],
            ['B0G4HCCBD4', 'ASICS Gel-Cover Sports Shoes', 'ASICS', '61sme14P78L', 'shoes', 'cricket', null],
            ['B0DPMXQ8DP', 'Nivia Carbonite 7.0 Football Studs', 'Nivia', '71SuP2pqxlL', 'shoes', 'football', null],
            ['B01LY88C1I', 'Vector X Striker Cricket Match Trouser', 'Vector X', '71P-xE6nQ0L', 'jerseys', 'cricket', null],
            ['B07RL9NCV6', 'SG Test Batting Legguards', 'SG', '91RoFeiSJkL', 'protection', 'cricket', null],
            ['B091SPVPKX', 'SG Blazetech Cricket Helmet', 'SG', '61knYFwj3DL', 'protection', 'cricket', null],
            ['B07QWSNTVY', 'Yonex ZR 100 Light Badminton Racket', 'Yonex', '71fbmu0JIeL', 'rackets', 'badminton', 'Popular'],
            ['B009Y7CT2C', 'Stag 4 Star Table Tennis Racquet', 'Stag', '61RjIs6btHL', 'rackets', 'table_tennis', null],
            ['B0CNK6ZYRH', 'Boldfit Cricket Stumps with Stand & Bails', 'Boldfit', '512faDBIriL', 'training', 'cricket', null],
            ['B0F1DD39NN', 'Protoner Training Cones, Set of 12', 'Protoner', '71zOpubQA6L', 'training', 'football', null],
            ['B09X5NF6WJ', 'SG 22 Yard X1 Wheelie Kit Bag', 'SG', '812JadBblQL', 'bags', 'cricket', null],
            ['B0CP2GRGHG', 'Hundred Cosmogear Badminton Kit Bag', 'Hundred', '71rjdgI17hL', 'bags', 'badminton', null],
            // Added 2026-12-02 so every "Shop by sport" tile has a real product photo.
            ['B00FEKT4OO', 'Nivia Engraver Basketball, Size 7', 'Nivia', '81f4weUqUzL', 'balls', 'basketball', null],
            ['B0094VXWSI', 'Nivia G-2020 Volleyball, 18 Panels', 'Nivia', '81HhYhxNYXL', 'balls', 'volleyball', null],
            ['B0CYPMBL6X', 'Aivin Pro Kabaddi League Shoes', 'Aivin', '71HM6YwbJEL', 'shoes', 'kabaddi', null],
            ['B0B75B9M2D', 'Boldfit Anti-Slip Yoga & Gym Mat, 6 mm', 'Boldfit', '6110q8vCTgL', 'training', 'fitness', 'Popular'],
            ['B07SYMKZL2', 'HEAD Geo Speed Tennis Racquet', 'HEAD', '51DsST6GUgL', 'rackets', 'tennis', null],
        ];

        foreach ($rows as $i => [$asin, $title, $brand, $imageId, $category, $sport, $badge]) {
            StoreProduct::firstOrCreate(
                ['product_url' => "https://www.amazon.in/dp/{$asin}"],
                [
                    'title' => $title,
                    'brand' => $brand,
                    'image' => $img($imageId),
                    'source' => 'amazon',
                    'category' => $category,
                    'sport' => $sport,
                    'badge' => $badge,
                    'is_active' => true,
                    'sort_order' => ($i + 1) * 10,
                ]
            );
        }
    }
}
