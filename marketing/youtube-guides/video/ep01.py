"""Ep. 01 — Where is the ActionBoard? (real phone, 1920x1080)   python ep01.py [voice|record|render|all]"""
from guide import main

# phone coordinates (1272x2772, Motorola edge 70 pro)
PULSE = (630, 660)
AB_CARD = (630, 900)
FINISHED = (333, 495)
TABS = {'Live': (132, 495), 'Finished': (333, 495), 'Scheduled': (534, 495),
        'District': (735, 495), 'State': (936, 495), 'Plans': (1137, 495)}
CREATE = (1104, 288)
NAV = {'Home': (147, 2586), 'Matches': (504, 2586), 'Chat': (771, 2586), 'Alerts': (948, 2586), 'Player': (1125, 2586)}

EP = {
    'id': 'ep01', 'slug': 'actionboard', 'kicker': 'HOW TO · EP 01',
    'steps': ['Pulse', 'ActionBoard', 'Find your way'],
    'scenes': [
        {   # cold open on the board itself
            'kind': 'title', 'title_html': 'Where is the<br><em>ActionBoard?</em>',
            'sub': 'Two taps from the home screen.',
            'setup': [('board', 'Finished')],
            'expect': 'Near you',
            'lines': [
                {'say': 'Every local match around you, live and finished, in one place.',
                 'do': [(0.6, ('swipe', 636, 2000, 636, 1300, 1400))]},
                {'say': 'This is the ActionBoard. It is two taps from the home screen. Let me show you.',
                 'do': [(1.2, ('swipe', 636, 1300, 636, 2000, 1400))]},
            ],
        },
        {
            'step': 'STEP 1 OF 2', 'title': 'Switch to Pulse', 'prog': 0,
            'bullets': ['You start on **Events**', 'Tap **Pulse** at the top'],
            'reveal': [1, 1, 2, 2],
            # back out to Pulse, then the Events lane, without restarting the app
            'setup': [('key', 'KEYCODE_BACK'), ('wait', 2.5), ('tap', 240, 660), ('wait', 3)],
            'expect': 'For You', 'stay': ['Events', 'Pulse'],
            'lines': [
                {'say': 'When you open Haraan, you land on Events. Concerts, shows, and what is on in your city.'},
                {'say': 'Cricket does not live here. Look at the top of the screen. Three lanes. Events, Pulse, and Store.',
                 'do': [(4.6, ('point', 240, 660, 0.7)), (5.4, ('point', *PULSE, 0.7)), (6.3, ('point', 1029, 660, 0.7))]},
                {'say': 'Tap Pulse.', 'do': [(0.3, ('tap', *PULSE))], 'hold': 0.4},
                {'say': 'Pulse is the sports side of Haraan. Grounds, turfs and courts near you, and the matches being played on them.'},
            ],
        },
        {
            'step': 'STEP 2 OF 2', 'title': 'Tap the ActionBoard card', 'prog': 1,
            'bullets': ['Right at the top of **Pulse**', 'Live count, or the **latest result**'],
            'reveal': [1, 2, 2, 2, 2],
            'expect': 'ActionBoard',
            'lines': [
                {'say': 'Right at the top, the card that says ActionBoard.', 'do': [(1.6, ('point', 300, 870, 1.0))]},
                {'say': 'When there is cricket on near you, it says how many matches are live, and the score moves inside it. When nothing is on, like right now, it shows the latest result from your area.'},
                {'say': 'Tap anywhere on the card.', 'do': [(0.9, ('tap', *AB_CARD))], 'hold': 0.6},
                {'say': 'You might see the Hero membership offer first. You do not need it for this. Tap Dismiss, at the top right.',
                 'do': [(0.2, ('tap_text', 'Dismiss'))], 'hold': 0.5},
                {'say': 'Nothing is live near me at the moment, so I will open Finished.', 'do': [(2.2, ('tap', *FINISHED))], 'hold': 0.8},
            ],
        },
        {
            'step': 'FIND YOUR WAY', 'title': 'What is on the board', 'prog': 2,
            'bullets': ['**Live · Finished · Scheduled**', '**District · State** rankings', '**+ Create** your own match'],
            'reveal': [1, 1, 1, 2, 3, 3, 3],
            'expect': 'Finished', 'stay': ['Finished', 'Create'],
            'lines': [
                {'say': 'Along the top: Live, Finished, Scheduled, District, State, and Plans.',
                 'do': [(0.8, ('point', *TABS['Live'], 0.6)), (1.4, ('point', *TABS['Finished'], 0.6)),
                        (2.2, ('point', *TABS['Scheduled'], 0.6)), (3.1, ('point', *TABS['District'], 0.6)),
                        (3.9, ('point', *TABS['State'], 0.6)), (4.7, ('point', *TABS['Plans'], 0.6))]},
                {'say': 'Live is what is being played right now, sorted by distance, so the ground down the road comes first. That is why Haraan asks for your location.'},
                {'say': 'Finished shows what was played near you. Who played, where, how far away, and who won.',
                 'do': [(1.0, ('swipe', 636, 2100, 636, 1200, 1600)), (4.4, ('swipe', 636, 1200, 636, 2100, 1400))]},
                {'say': 'District and State rank the players around you. Every match you play counts towards them.',
                 'do': [(0.2, ('point', *TABS['District'], 0.9)), (1.0, ('point', *TABS['State'], 0.9))]},
                {'say': 'Top right, the blue Create button starts your own match. That is episode three.',
                 'do': [(1.2, ('point', *CREATE, 1.4))]},
                {'say': 'And the bar at the bottom. Home, Matches, Chat, Alerts, and Player.',
                 'do': [(1.4, ('point', *NAV['Home'], 0.6)), (2.1, ('point', *NAV['Matches'], 0.6)),
                        (2.8, ('point', *NAV['Chat'], 0.6)), (3.5, ('point', *NAV['Alerts'], 0.6)),
                        (4.3, ('point', *NAV['Player'], 0.8))]},
                {'say': 'Player, on the far right, is your profile. That is episode two.',
                 'do': [(0.3, ('point', *NAV['Player'], 1.4))], 'hold': 0.3},
            ],
        },
        {
            'kind': 'title', 'title_html': 'Pulse, then the<br><em>ActionBoard card.</em>',
            'sub': 'Next: **Ep. 02 — create your player profile.**',
            'lines': [
                {'say': 'That is it. Pulse, then the ActionBoard card.'},
                {'say': 'Next video: setting up your player profile, so your matches count. Subscribe, so you do not miss it.', 'hold': 1.0},
            ],
        },
    ],
}

if __name__ == '__main__':
    main(EP)
