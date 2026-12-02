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
            // Wider range, added 2026-12-02 (non-sponsored; mostly 4★+ with hundreds to thousands of reviews).
            ['B06XPCT8V8', 'Cosco Light Cricket Tennis Balls, Pack of 6', 'Cosco', '71QtQyiWYJL', 'balls', 'cricket', null],
            ['B0BLSK7SHQ', 'Cosco Hurricane Football, Size 5', 'Cosco', '718KlVXGfYL', 'balls', 'football', null],
            ['B00ID6OZXQ', 'Cosco Hi-Grip Basketball, Size 7', 'Cosco', '71epBmXlfpL', 'balls', 'basketball', null],
            ['B00ID6OV4E', 'Cosco Super Volley Volleyball', 'Cosco', '71l7mIp8MtL', 'balls', 'volleyball', null],
            ['B0759LLTMY', 'Cosco All Court Tennis Balls, Pack of 3', 'Cosco', '61REk195UiL', 'balls', 'tennis', null],
            ['B08SQK9Y8W', 'Stag 3 Star Table Tennis Balls, Pack of 3', 'Stag', '51oJPU1Op1L', 'balls', 'table_tennis', null],
            ['B09TPF9TWT', 'SG Savage Spike 1.0 Cricket Shoes', 'SG', '51iJ+jXdLdL', 'shoes', 'cricket', null],
            ['B0FQY5F88C', 'adidas F50 Messi Club Football Boots', 'adidas', '61zFZJdhvRL', 'shoes', 'football', null],
            ['B0DK1FQ48J', 'Yonex V100-i Badminton Shoes', 'Yonex', '81G4OWzceUL', 'shoes', 'badminton', null],
            ['B0CYT1LMVQ', 'ASICS Gel-Contend 9 Running Shoes', 'ASICS', '51ujuDVsSaL', 'shoes', 'any', null],
            ['B0H3HYMG91', 'Pilania\'s Kabaddi & Kho Kho Shoes', 'Pilania\'s', '512-Dn-tWmL', 'shoes', 'kabaddi', null],
            ['B00L7KY1W0', 'SG Club Full Sleeve Cricket Shirt', 'SG', '81Lu4xfiaqL', 'jerseys', 'cricket', null],
            ['B0CZJBH3G1', 'ATICX Quick-Dry Sports T-Shirt', 'ATICX', '51wcu7N4X7L', 'jerseys', 'any', null],
            ['B0DGX12XXV', 'SWAGR Sports Ankle Socks, 12 Pairs', 'SWAGR', '81ftVn2v5gL', 'jerseys', 'any', null],
            ['B00IDANBSW', 'SG Ecolite Batting Gloves', 'SG', '61u0+Y8G2fL', 'protection', 'cricket', null],
            ['B08L72HTYX', 'DSC Armor Abdominal Guard', 'DSC', '51TpyIqRyvL', 'protection', 'cricket', null],
            ['B079DRF5HP', 'Nivia Classic Shin Guards', 'Nivia', '71mcPuBsbRL', 'protection', 'football', null],
            ['B0C61ZKNBZ', 'Nivia Knitted Knee Support, Pair', 'Nivia', '81bK3VobvPL', 'protection', 'any', null],
            ['B07BY89TQY', 'Yonex Nanoray Light 18i Badminton Racquet', 'Yonex', '61tN03GPgTL', 'rackets', 'badminton', 'Popular'],
            ['B08WQ2THFG', 'Yonex Astrox Lite 27i Badminton Racquet', 'Yonex', '71vN1wh17jL', 'rackets', 'badminton', null],
            ['B098DW1YTS', 'Li-Ning Mega Power Badminton Racquet', 'Li-Ning', '61y6hYZ3s0L', 'rackets', 'badminton', null],
            ['B00I7QXFTC', 'GKI Offensive XX Table Tennis Racquet', 'GKI', '813DkLDlHPL', 'rackets', 'table_tennis', null],
            ['B01AWLHRSO', 'Wilson Federer Team Tennis Racquet', 'Wilson', '61YARwXt2-L', 'rackets', 'tennis', null],
            ['B01KK5LOVI', 'Li-Ning GP-20 Racquet Grip', 'Li-Ning', '61kuqvrGntL', 'training', 'badminton', null],
            ['B097Q94P1X', 'AMZ Cricket Batting Practice Net', 'AMZ Sports Nets', '71wiTVTt7JL', 'training', 'cricket', null],
            ['B09G3LDHB6', 'Serveuttam Agility Ladder, 8 m', 'Serveuttam', '71h7lcQDRLL', 'training', 'football', null],
            ['B00ICCYIRO', 'Nivia Double Action Ball Pump', 'Nivia', '61avz3qDG2L', 'training', 'any', 'Popular'],
            ['B09QQBNYBD', 'Boldfit Heavy Resistance Band', 'Boldfit', '614h3QiOt8L', 'training', 'fitness', 'Popular'],
            ['B0FY2G5SY9', 'Boldfit Adjustable Skipping Rope', 'Boldfit', '61im8fKw6rL', 'training', 'fitness', 'Popular'],
            ['B09W5LHL7G', 'Lifelong Hex Dumbbells, 2 kg Pair', 'Lifelong', '51+b9IWWbjL', 'training', 'fitness', 'Popular'],
            ['B08HQCX3DP', 'Fitness Mantra Anti-Skid Yoga Mat, 6 mm', 'Fitness Mantra', '61-w1cccjwL', 'training', 'fitness', 'Popular'],
            ['B0FYGFXH18', 'Milton Comet Steel Water Bottle, 1 L', 'Milton', '61QFXs+xiLL', 'training', 'any', null],
            ['B07G2HPPHM', 'SS Camo Duffle Kit Bag', 'SS', '61ToK2zTyiL', 'bags', 'cricket', null],
            ['B071KNXQ7Y', 'Nivia Beast Gym Bag', 'Nivia', '71PR+aC+U1L', 'bags', 'any', null],
            ['B098FFTDKT', 'Gear Cross Training Duffle Bag, 26 L', 'Gear', '71NCBNSS4oL', 'bags', 'any', 'Popular'],
            ['B0CCD8GJH8', 'Nivia String 2.0 Drawstring Backpack', 'Nivia', '41brgz-IXlL', 'bags', 'any', null],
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
