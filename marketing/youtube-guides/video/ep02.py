"""Ep. 02 — Create your player profile (real phone, 1920x1080)   python ep02.py [voice|record N,M|render]

Records the real 3-step setup on a fresh account ("Hey Member!"). It can only run ONCE per
account (the profile then exists), so it is recorded in chunks with checks in between, and
pauses at the selfie for a person to take the photo.
Demo player: Haraan Demo · @haraandemo · 1 Jan 2000 · Male · Andhra Pradesh, YSR Kadapa ·
Cricket · Batsman · Right-hand · Right-arm medium.
"""
from guide import main

PLAYER = (1125, 2586)

EP = {
    'id': 'ep02', 'slug': 'player-profile', 'kicker': 'HOW TO · EP 02',
    'steps': ['Start', 'You', 'Where', 'Your game'],
    'scenes': [
        {
            'kind': 'title', 'title_html': 'Make your<br><em>player profile.</em>',
            'sub': 'Three steps. Done once.',
            'setup': [('board', 'Finished')],
            'expect': 'Near you',
            'lines': [
                {'say': 'Runs, wickets, your district rank, your trust score. None of it exists until you set up your player profile.'},
                {'say': 'It is three steps, and you only do it once. Here is how.', 'hold': 0.4},
            ],
        },
        {
            'step': 'START HERE', 'title': 'Tap Player', 'prog': 0,
            'bullets': ['ActionBoard → **Player**', 'New account → setup opens'],
            'reveal': [1, 2],
            'expect': 'Finished', 'stay': ['Finished', 'Player profile'],
            'lines': [
                {'say': 'On the ActionBoard, tap Player, at the bottom right.', 'do': [(2.5, ('tap', *PLAYER))], 'hold': 0.8},
                {'say': 'A new account goes straight into setup. Player profile, step one of three.',
                 'do': [(4.2, ('point', 1155, 273, 1.4))]},
            ],
        },
        {
            'step': 'STEP 1 OF 3', 'title': "Let's start with you", 'prog': 1,
            'bullets': ['Photo · **optional**', 'Name → **@username**', 'Date of birth, gender'],
            'reveal': [1, 1, 2, 2, 3, 3],
            'expect': 'Full name', 'stay': ['Player profile', 'Date of birth', 'Done'],
            'lines': [
                {'say': 'Step one. Let us start with you.'},
                {'say': 'A profile photo is optional here, so you can add one later.', 'do': [(1.0, ('point', 636, 861, 1.6))]},
                {'say': 'Type your full name.', 'do': [(0.7, ('tap', 636, 1413)), (1.5, ('text', 'Haraan Demo'))], 'hold': 1.2},
                {'say': 'Haraan fills in a username from your name, and checks that it is free. It is how players find you when they add you to a match.',
                 'do': [(0.1, ('key', 'KEYCODE_BACK')), (3.4, ('point', 636, 1584, 1.8))]},
                {'say': 'Then your date of birth. Scroll to your year, and tap Done.',
                 'do': [(1.4, ('tap', 636, 1956)), (3.0, ('swipe', 1003, 1900, 1003, 2404, 1500)), (5.2, ('tap', 636, 2598))], 'hold': 0.8},
                {'say': 'Pick your gender, and tap Continue.', 'do': [(1.0, ('tap', 243, 2300)), (2.6, ('tap', 636, 2586))], 'hold': 1.0},
            ],
        },
        {
            'step': 'STEP 2 OF 3', 'title': "Where you're from", 'prog': 2,
            'bullets': ['**State**, then **District**', 'Type to search', 'Extras are **optional**'],
            'reveal': [1, 2, 2, 2, 2, 3],
            'expect': 'State', 'stay': ['Player profile', 'Search', 'State', 'District'],
            'lines': [
                {'say': 'Step two. Where you are from. Every player has a home ground.'},
                {'say': 'Tap State. A sheet comes up with a search box. Type a few letters.',
                 'do': [(1.0, ('tap', 636, 885)), (3.4, ('tap', 636, 1383)), (4.4, ('text', 'andh'))], 'hold': 0.8},
                {'say': 'Andhra Pradesh.', 'do': [(0.5, ('tap', 300, 1599))], 'hold': 0.8},
                {'say': 'Then District. Type, K A D, and there is Y S R Kadapa.',
                 'do': [(0.6, ('tap', 636, 1182)), (1.8, ('tap', 636, 1383)), (2.6, ('text', 'kad')), (4.4, ('tap', 216, 1599))], 'hold': 1.0},
                {'say': 'This one matters. Haraan leaderboards are district first, then state. So pick where you actually play.'},
                {'say': 'Birth place, height and nationality are optional. Tap Continue.',
                 'do': [(0.6, ('point', 636, 1500, 1.4)), (3.6, ('tap', 636, 2586))], 'hold': 1.0},
            ],
        },
        {
            'step': 'STEP 3 OF 3', 'title': 'Your game', 'prog': 3,
            'bullets': ['Your **main sport**', '**Role** and **batting**', '**Bowling** style'],
            'reveal': [1, 1, 2, 2, 3, 3],
            'expect': 'Choose your sport', 'stay': ['Player profile', 'Bowling style', 'Right-arm medium'],
            'lines': [
                {'say': 'Step three. Your game. The part everyone wants to know.'},
                {'say': 'Pick your main sport. Cricket is already ticked. Your profile still covers all eight sports.',
                 'do': [(2.4, ('point', 333, 885, 1.4))]},
                {'say': 'Your role. I am a batsman.', 'do': [(1.4, ('tap', 333, 1719))], 'hold': 0.4},
                {'say': 'Batting. Right hand.', 'do': [(0.8, ('tap', 333, 2160))], 'hold': 0.4},
                {'say': 'And bowling style. Right arm medium. If you do not bowl, there is an option for that too.',
                 'do': [(0.2, ('swipe', 636, 2200, 636, 1200, 500)), (1.3, ('tap', 636, 2238)), (3.0, ('tap', 285, 1719))], 'hold': 0.8},
                {'say': 'Tap Create profile.', 'do': [(0.8, ('tap', 636, 2586))], 'hold': 3.4},
            ],
        },
        {
            'step': 'WHAT YOU GET', 'title': 'Your player profile', 'prog': 3,
            'bullets': ['Name, sport, style, district', 'Haraan ID and trust', 'Rank and XP start with **your first match**'],
            'reveal': [2, 3, 3],
            'lines': [
                {'say': 'And there it is. Your name, your sport and style, your age, your district, your Haraan I D, and your trust score.',
                 'do': [(1.5, ('point', 200, 456, 1.2)), (3.4, ('point', 420, 549, 1.2)), (6.0, ('point', 520, 1023, 1.2)), (8.0, ('point', 300, 1095, 1.4))]},
                {'say': 'Your rank, your career figures and your XP all start with your first match, once both captains confirm the result.',
                 'do': [(2.0, ('point', 636, 1632, 1.8))]},
                {'say': 'And the button right there takes you straight to creating one.', 'do': [(2.2, ('point', 636, 2157, 1.6))], 'hold': 0.6},
            ],
        },
        {
            'kind': 'title', 'title_html': 'Three steps.<br><em>Ready to play.</em>',
            'sub': 'Next: **Ep. 03 — create a gully match.**',
            'lines': [
                {'say': 'That is it. Three steps, done once.'},
                {'say': 'Next video: creating a gully cricket match, so your profile has something to show. Subscribe, so you do not miss it.', 'hold': 1.0},
            ],
        },
    ],
}

if __name__ == '__main__':
    main(EP)
