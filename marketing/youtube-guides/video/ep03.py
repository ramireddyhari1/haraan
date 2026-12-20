"""Ep. 03 — Create a gully cricket match (real phone, 1920x1080)   python ep03.py [voice|record|render|all]

Records a PRIVATE match with guest players only, so nothing shows on anyone's board and no
real player is attached. Ep. 04 scores this same match.
"""
from guide import main

CREATE = (1104, 288)
NEXT = (636, 2586)                    # Continue / Create Match / Start Match
BACK = ('key', 'KEYCODE_BACK')        # only ever while the keyboard is open
SWIPE_END = ('swipe', 636, 2200, 636, 500, 500)

EP = {
    'id': 'ep03', 'slug': 'create-gully-match', 'kicker': 'HOW TO · EP 03',
    'steps': ['Sport', 'Type', 'Rules', 'Teams', 'Review', 'Toss'],
    'scenes': [
        {
            'kind': 'title', 'title_html': 'Create a<br><em>gully match.</em>',
            'sub': 'Five steps, then the toss.',
            'setup': [('board', 'Finished')],
            'lines': [
                {'say': 'Six overs, a tennis ball, and two teams from the street.',
                 'do': [(0.5, ('swipe', 636, 2000, 636, 1300, 1400))]},
                {'say': 'Here is how to put that match on Haraan, so everyone can follow it, ball by ball.',
                 'do': [(0.6, ('swipe', 636, 1300, 636, 2000, 1400))]},
            ],
        },
        {
            'step': 'START HERE', 'title': 'Tap + Create',
            'expect': 'Finished', 'stay': ['Finished', 'Create Match'],
            'bullets': ['On the **ActionBoard**', 'Top right, the blue button'],
            'lines': [
                {'say': 'On the ActionBoard, top right, tap the blue Create button.', 'do': [(2.7, ('tap', *CREATE))], 'hold': 0.4},
                {'say': 'It is five steps, and the header counts them for you. Step one of five.',
                 'do': [(2.6, ('point', 330, 318, 1.4))]},
            ],
        },
        {
            'step': 'STEP 1 OF 5', 'title': 'What are you playing?', 'prog': 0,
            'expect': 'What are you playing?', 'stay': ['Create Match'],
            'bullets': ['**Cricket** is already ticked', 'Eight sports in the list'],
            'reveal': [1, 2, 2],
            'lines': [
                {'say': 'What are you playing? Cricket is already ticked. T20, T10, or Gully.', 'do': [(1.6, ('point', 636, 858, 1.4))]},
                {'say': 'There are eight sports here, and every screen after this changes to suit. Football will not ask you about overs.',
                 'do': [(1.0, ('swipe', 636, 2100, 636, 1300, 900)), (4.6, ('swipe', 636, 1300, 636, 2100, 900))]},
                {'say': 'Tap Continue.', 'do': [(0.4, ('tap', *NEXT))], 'hold': 0.5},
            ],
        },
        {
            'step': 'STEP 2 OF 5', 'title': 'Public or private', 'prog': 1,
            'expect': 'What kind of match?', 'stay': ['Create Match'],
            'bullets': ['**Public** · ranked, earns XP', '**Private** · a scoreboard only', '**Casual / Gully** · up to 25 XP'],
            'reveal': [1, 2, 3, 3, 3, 3, 3],
            'lines': [
                {'say': 'What kind of match? First, Public or Private.',
                 'do': [(1.5, ('point', 348, 864, 0.8)), (2.5, ('point', 930, 864, 0.8))]},
                {'say': 'Public is ranked. It earns XP, counts towards your district rank, and shows up for players nearby. Private is just a scoreboard, for your group.'},
                {'say': 'Casual, Gully, is friendly and self scored, and worth up to twenty five XP.', 'do': [(0.6, ('point', 636, 1146, 1.6))]},
                {'say': 'Local League needs Haraan to set it up for you, and Tournament has its own setup.',
                 'do': [(0.9, ('point', 1029, 1401, 1.2)), (3.2, ('point', 1086, 1656, 1.2))]},
                {'say': 'And read the blue box. That XP unlocks once both captains confirm the result.', 'do': [(1.4, ('point', 636, 1929, 1.6))]},
                {'say': 'For this demo, I will make it Private, so it does not appear on anyone\'s board. For your real game, keep it Public.',
                 'do': [(3.4, ('tap', 930, 864))]},
                {'say': 'Tap Continue.', 'do': [(0.4, ('tap', *NEXT))], 'hold': 0.5},
            ],
        },
        {
            'step': 'STEP 3 OF 5', 'title': 'Format and ground', 'prog': 2,
            'expect': 'Format & rules', 'stay': ['Create Match'],
            'bullets': ['**Gully** · six overs', 'The **ball** you really use', 'The **ground** you play on'],
            'reveal': [1, 2, 3, 3, 3, 3, 3],
            'lines': [
                {'say': 'Format and rules. It starts on T20. Tap Gully, for six overs, or Custom, to set your own.',
                 'do': [(2.5, ('tap', 330, 1122))]},
                {'say': 'Then the ball. Tennis, tape, rubber, cork, synthetic, leather, or season. Say what you are really using.',
                 'do': [(1.0, ('point', 156, 1446, 1.2))]},
                {'say': 'Then the ground you play on. Natural turf, matting, cement, astro turf, mud, or a box.',
                 'do': [(0.8, ('swipe', 636, 2200, 636, 900, 400))]},
                {'say': 'Players per side starts at eleven. I will bring it down to six.',
                 'do': [(2.7, ('tap', 108, 1755)), (3.1, ('tap', 108, 1755)), (3.5, ('tap', 108, 1755)),
                        (3.9, ('tap', 108, 1755)), (4.3, ('tap', 108, 1755))], 'hold': 0.3},
                {'say': 'On a public match, Haraan asks for your location here, so nearby players can find it. Name the ground the way locals call it.',
                 'do': [(4.2, ('point', 636, 2049, 1.4))]},
                {'say': 'Played at a booked Haraan turf? Tick this box. Booked turfs verify the result on their own, for full XP.',
                 'do': [(1.3, ('point', 1155, 2322, 1.6))]},
                {'say': 'Tap Continue.', 'do': [(0.4, ('tap', *NEXT))], 'hold': 0.5},
            ],
        },
        {
            'step': 'STEP 4 OF 5', 'title': 'Teams and squads', 'prog': 3,
            'expect': 'Teams & squads', 'stay': ['Create Match'],
            'bullets': ['Name both sides', 'Add players by **@username**', 'Not on Haraan? Add a **guest**'],
            'reveal': [1, 1, 1, 2, 3, 3, 3, 3, 3],
            'lines': [
                {'say': 'Teams and squads. Name both sides.',
                 'do': [(1.2, ('tap', 636, 942)), (1.8, ('text', 'Sunday Strikers'))], 'hold': 1.6},
                {'say': 'The box says, search team by name. If you have saved a team before, typing its name loads the whole squad.',
                 'do': [(0.2, BACK)]},
                {'say': 'Pick a team icon, or upload your own.', 'do': [(1.0, ('tap', 297, 1371))]},
                {'say': 'Then add your teammates by their username. Registered players earn XP.',
                 'do': [(0.9, ('point', 636, 1551, 1.6))]},
                {'say': 'A friend not on Haraan yet? Tap Add guest, type the name, and tap plus.',
                 'do': [(1.6, ('tap', 195, 1692)), (2.5, ('tap', 555, 1737)), (3.2, ('text', 'Ravi')), (4.4, ('tap', 1113, 1275))],
                 'hold': 0.8},
                {'say': 'Guests fill the side, but they do not earn XP.',
                 'do': [(0.5, ('tap', 195, 1254)), (1.3, ('tap', 555, 1299)), (2.0, ('text', 'Kiran')), (3.0, ('tap', 1113, 1296))],
                 'hold': 0.9},
                {'say': 'Now the other team.',
                 'do': [(0.2, SWIPE_END), (1.0, SWIPE_END), (1.9, ('tap', 636, 567)), (2.5, ('text', 'Lakeside Lions'))], 'hold': 2.4},
                {'say': 'And their bowler, as a guest too.',
                 'do': [(0.1, BACK), (0.8, ('tap', 195, 1329)), (1.6, ('tap', 555, 1374)), (2.3, ('text', 'Mahesh')), (3.4, ('tap', 1113, 1290))],
                 'hold': 1.4},
                {'say': 'Registered players also get a C and a V C button, for captain and vice captain. Then tap Continue.',
                 'do': [(5.6, ('tap', *NEXT))], 'hold': 0.6},
            ],
        },
        {
            'step': 'STEP 5 OF 5', 'title': 'Review and create', 'prog': 4,
            'expect': 'Review & create', 'stay': ['Create Match', 'Toss'],
            'bullets': ['Check it once', '**Play now** or **Schedule**'],
            'reveal': [1, 1, 2, 2],
            'lines': [
                {'say': 'Review and create. One last look, before it goes live.'},
                {'say': 'Mode, sport, type, format and ball, the ground, players per side, the venue, and the squads.',
                 'do': [(0.2, ('point', 330, 906, 0.7)), (0.9, ('point', 330, 1008, 0.7)), (1.6, ('point', 330, 1110, 0.7)),
                        (2.3, ('point', 330, 1212, 0.7)), (3.4, ('point', 330, 1314, 0.7)), (4.1, ('point', 330, 1416, 0.7)),
                        (5.2, ('point', 330, 1518, 0.7)), (6.0, ('point', 330, 1620, 0.8))]},
                {'say': 'Then, when. Play now, and the toss runs right away. Or Schedule, and pick a date and a time.',
                 'do': [(1.2, ('point', 354, 2058, 1.2)), (3.9, ('point', 918, 2058, 1.2))]},
                {'say': 'I am playing now. Tap Create Match.', 'do': [(2.0, ('tap', *NEXT))], 'hold': 1.5},
            ],
        },
        {
            'step': 'THE TOSS', 'title': 'Toss and lineup', 'prog': 5,
            'expect_px': ((500, 774), (239, 200, 97), 45),     # the gold toss coin (screen reader can't see this screen)
            'bullets': ['Tap the coin, or just pick', '**Striker · non-striker · bowler**'],
            'reveal': [1, 1, 1, 2, 2, 2],
            'lines': [
                {'say': 'The toss. Tap the coin if you want Haraan to flip it.', 'do': [(2.3, ('tap', 636, 774))], 'hold': 1.8},
                {'say': 'Or just tell it who won the toss, and whether they chose to bat, or bowl.',
                 'do': [(2.0, ('tap', 390, 1410)), (3.8, ('tap', 354, 1737))]},
                {'say': 'Then tap the button at the bottom.', 'do': [(1.0, ('tap', *NEXT))], 'hold': 1.0},
                {'say': 'Now, the opening lineup, drawn on a pitch. Striker, non striker, and this button swaps them.',
                 'do': [(4.3, ('point', 636, 951, 1.4))]},
                {'say': 'Tap the empty slot, and pick the opening bowler.',
                 'do': [(1.2, ('tap', 894, 636)), (2.4, ('tap', 636, 1710))], 'hold': 1.0},
                {'say': 'Then tap Start Match.', 'do': [(0.9, ('tap', *NEXT))], 'hold': 2.6},
            ],
        },
        {
            'kind': 'title', 'title_html': 'Your match<br><em>is live.</em>',
            'sub': 'Private? Share the code with your group.<br>Next: **Ep. 04 — score it, ball by ball.**',
            'lines': [
                {'say': 'Your match is live. Because it is private, Haraan gives you a share code. Send it to your group, and they can follow the score, ball by ball.'},
                {'say': 'Next video, scoring it. Every button on the keypad, including wide plus one. Subscribe, so you do not miss it.', 'hold': 1.0},
            ],
        },
    ],
}

if __name__ == '__main__':
    main(EP)
