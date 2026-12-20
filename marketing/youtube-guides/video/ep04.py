"""Ep. 04 — Score a match: every situation (real phone, 1920x1080)   python ep04.py [voice|record|render|all]

Scores the private, guest-only match build/setup_ep04_match.py creates (Sunday Strikers:
Ravi, Kiran, Suresh, Arjun · Lakeside Lions: Mahesh, Naveen) and ends it on camera.
"""
from guide import main

SCORE = (894, 249)
BALL1 = (636, 2130)                    # the full-width BALL before the first ball
BALL = (435, 2130)                     # BALL once the UNDO panel sits beside it
UNDO_PANEL = (1059, 2130)
K = {'0': (165, 1812), '1': (480, 1812), '2': (792, 1812), '3': (1104, 1812),
     '4': (165, 2100), '6': (480, 2100), '57': (792, 2100), 'UNDO': (1104, 2100),
     'WD': (165, 2349), 'NB': (480, 2349), 'BYE': (792, 2349), 'LB': (1104, 2349), 'OUT': (636, 2574)}
BOX = (1107, 1386)                     # "Extra + run"
DEAD = (1119, 1569)
FLAG, MIC, PLUS = (612, 267), (753, 267), (894, 267)
SCORER = ['Sunday Strikers']           # the scorer's title
# dialogs and sheets open as their own windows, so the reader sees only them
WICKET = SCORER + ['How was the batter out?', 'Runs completed before the run out?', 'Who was run out?',
                   'Who ran them out?', 'Send in']
OVER = SCORER + ['Who bowls this over?', 'Bowl', 'BOWLING TYPE', 'Pace']
STOP = SCORER + ['Stop play', 'PLAY STOPPED', 'Resume play', 'End match', 'End match for good', 'SS vs LL']

EP = {
    'id': 'ep04', 'slug': 'score-a-match', 'kicker': 'HOW TO · EP 04',
    'steps': ['Open', 'Every ball', 'Extras', 'Mistakes', 'Wickets', 'Over', 'Stoppages'],
    'scenes': [
        {
            'kind': 'title', 'title_html': 'Score every<br><em>situation.</em>',
            'sub': 'Wides, no balls, **WD+1**, run outs, rain.',
            'expect': 'Score',
            'lines': [
                {'say': 'Wides, no balls, wide plus one, run outs, and rain.'},
                {'say': 'Every button on the Haraan scorer, and what to do when the over goes weird.'},
            ],
        },
        {
            'step': 'START HERE', 'title': 'Open the scorer', 'prog': 0,
            'bullets': ['Your match → **Score**', 'Score, batters, bowler, **this over**'],
            'reveal': [1, 2, 2],
            'expect': 'Score', 'stay': ['Score', 'Sunday Strikers'],
            'lines': [
                {'say': 'Open your match. Top right, tap Score.', 'do': [(2.1, ('tap', *SCORE))], 'hold': 0.8},
                {'say': 'This is the scorer. The score, and the overs. The two batters, with the striker highlighted. The bowler. And this over.',
                 'do': [(1.6, ('point', 165, 450, 0.9)), (3.6, ('point', 330, 876, 1.0)), (6.2, ('point', 300, 1140, 0.9)), (7.4, ('point', 400, 1383, 1.0))]},
                {'say': 'Up top, the flag stops play, the mic is live commentary, and plus adds a camera. That is episode five.',
                 'do': [(1.4, ('point', *FLAG, 0.8)), (2.6, ('point', *MIC, 0.8)), (4.2, ('point', *PLUS, 0.9))]},
            ],
        },
        {
            'step': 'EVERY BALL', 'title': 'Ball, then the result', 'prog': 1,
            'bullets': ['Bowler runs in → **BALL**', 'Then tap **what happened**'],
            'reveal': [1, 1, 2, 2, 2, 2, 2],
            'expect': 'BALL', 'stay': SCORER,
            'lines': [
                {'say': 'Here is the rhythm. Two taps a ball. When the bowler runs in, tap Ball.', 'do': [(4.3, ('tap', *BALL1))], 'hold': 0.3},
                {'say': 'That tells everyone watching that a ball is in the air. And if a camera is on the match, this is what starts it filming.'},
                {'say': 'Now the keypad. Top row. Nought, one, two, three. Nought is a dot ball.',
                 'do': [(1.6, ('point', *K['0'], 0.6)), (2.3, ('point', *K['1'], 0.6)), (2.9, ('point', *K['2'], 0.6)), (3.5, ('point', *K['3'], 0.6))]},
                {'say': 'Then four, six, five or seven for the odd ones, and Undo.',
                 'do': [(0.4, ('point', *K['4'], 0.6)), (1.0, ('point', *K['6'], 0.6)), (1.8, ('point', *K['57'], 0.8)), (3.6, ('point', *K['UNDO'], 0.7))]},
                {'say': 'Then the extras. Wide, no ball, bye, and leg bye. And Out, in red.',
                 'do': [(1.2, ('point', *K['WD'], 0.6)), (1.8, ('point', *K['NB'], 0.6)), (2.4, ('point', *K['BYE'], 0.6)),
                        (3.2, ('point', *K['LB'], 0.6)), (4.3, ('point', *K['OUT'], 0.9))]},
                {'say': 'Ravi pushes it for a single. Tap one.', 'do': [(2.1, ('tap', *K['1']))], 'hold': 0.6},
                {'say': 'One run. And because they ran one, the strike changes ends by itself.', 'do': [(3.6, ('point', 936, 918, 1.2))]},
            ],
        },
        {
            'step': 'EVERY BALL', 'title': 'Fours and sixes', 'prog': 1,
            'bullets': ['**BALL**, then **4**', '**BALL**, then **6**'],
            'reveal': [1, 2, 2],
            'expect': 'BALL', 'stay': SCORER,
            'lines': [
                {'say': 'Next ball. Tap Ball, and four.', 'do': [(1.0, ('tap', *BALL)), (2.3, ('tap', *K['4']))], 'hold': 0.8},
                {'say': 'Ball, and six.', 'do': [(0.2, ('tap', *BALL)), (1.2, ('tap', *K['6']))], 'hold': 1.0},
                {'say': 'Every ball lands in the over, right here.', 'do': [(1.6, ('point', 330, 1383, 1.4))]},
            ],
        },
        {
            'step': 'THE TRICKY ONE', 'title': 'Wide plus one', 'prog': 2,
            'bullets': ['Tap **BALL** first', 'Drag **WD** into **Extra + run**', 'Then drag the **1**'],
            'reveal': [1, 1, 1, 2, 3, 3, 3, 3],
            'expect': 'BALL', 'stay': SCORER,
            'lines': [
                {'say': 'Now the one everybody gets stuck on. A wide, and the batters ran one.'},
                {'say': 'Tap Ball first.', 'do': [(0.5, ('tap', *BALL))], 'hold': 0.4},
                {'say': 'Tapping W D gives you one run. But they ran, so it is two. See this box, at the end of the over? It says, extra plus run.',
                 'do': [(6.0, ('point', *BOX, 1.8))]},
                {'say': 'Press the W D key, and drag it into the box.', 'do': [(2.1, ('drag', *K['WD'], *BOX, 900))], 'hold': 0.8},
                {'say': 'Now it says, W D, plus question mark. Drag the one in.', 'do': [(2.9, ('drag', *K['1'], *BOX, 900))], 'hold': 0.9},
                {'say': 'Two runs. The over has not moved, and there is a seventh slot, because that ball is bowled again.',
                 'do': [(4.0, ('point', 560, 1383, 1.4))]},
                {'say': 'And because they ran, they crossed. Haraan swaps the strike for you.', 'do': [(2.6, ('point', 636, 876, 1.4))]},
                {'say': 'No ball plus four works the same way. Drag N B in, then the four.'},
            ],
        },
        {
            'step': 'MISTAKES', 'title': 'Dead ball and Undo', 'prog': 3,
            'freeze_after': 28.2,          # a carrier notification slid in after the last tap
            'bullets': ['No ball bowled? **Dead ball**', 'Wrong key? **Undo**'],
            'reveal': [1, 1, 2, 2],
            'expect': 'BALL', 'stay': SCORER,
            'lines': [
                {'say': 'Tap Ball. The bowler pulled out, or there is something on the pitch? Tap Dead ball, and it never happened.',
                 'do': [(0.4, ('tap', *BALL)), (5.1, ('tap', *DEAD))], 'hold': 0.8},
                {'say': 'Scored the wrong thing? Watch. Ball, and two.', 'do': [(2.4, ('tap', *BALL)), (3.3, ('tap', *K['2']))], 'hold': 1.0},
                {'say': 'Oops, that was a dot. Tap Undo. It takes the two back, and the ball is still in play.', 'do': [(1.4, ('point', *UNDO_PANEL, 0.9)), (2.4, ('tap', *UNDO_PANEL))], 'hold': 0.8},
                {'say': 'So just tap what really happened. Nought.', 'do': [(2.3, ('tap', *K['0']))], 'hold': 1.0},
            ],
        },
        {
            'step': 'WICKETS', 'title': 'Out, and who comes in', 'prog': 4,
            'bullets': ['**How** was the batter out?', 'Run out: runs, **who**, fielder', '**Send in** the next batter'],
            'reveal': [1, 1, 2, 2, 2, 3],
            'expect': 'How was the batter out?', 'stay': WICKET,
            'lines': [
                {'say': 'Now a wicket. After Ball, tap the red Out, and Haraan asks how the batter was out.', 'hold': 0.4},
                {'say': 'How was the batter out? Bowled, caught, L B W, run out, or stumped. I will take run out, because it asks the most.',
                 'do': [(7.6, ('tap', 636, 1707))], 'hold': 0.6},
                {'say': 'Runs completed before the run out. Nought, if they were out going for the first run. They got one.',
                 'do': [(5.6, ('tap', 531, 1545))], 'hold': 0.6},
                {'say': 'Who was run out? Either batter can be, at either end. It was Kiran.', 'do': [(4.1, ('tap', 636, 1584))], 'hold': 0.4},
                {'say': 'Who ran them out? Tap the fielder. Not sure? Say so. An honest blank beats a wrong name.',
                 'do': [(0.6, ('tap_text', 'Naveen'))], 'hold': 0.8},
                {'say': 'Then send in the next batter.', 'do': [(0.2, ('tap_text', 'Suresh'))], 'hold': 2.0},
            ],
        },
        {
            'step': 'END OF THE OVER', 'title': 'Confirm the over', 'prog': 5,
            'bullets': ['Sixth ball → **CONFIRM**', '**Who bowls** the next over', 'Mid-over? **Change**, with a reason'],
            'reveal': [1, 1, 1, 2, 2, 3],
            'expect': 'BALL', 'stay': OVER,
            'lines': [
                {'say': 'One more ball. Ball, and a single. That is six.', 'do': [(1.1, ('tap', *BALL)), (2.0, ('tap', *K['1']))], 'hold': 0.8},
                {'say': 'The big key now says Confirm. The over is not closed until you press it, so check the six balls in the strip first.',
                 'do': [(1.3, ('point', *BALL, 1.2)), (5.2, ('point', 400, 1383, 1.4))]},
                {'say': 'Confirm.', 'do': [(0.2, ('tap', *BALL))], 'hold': 1.0},
                {'say': 'New over, new bowler. Mahesh cannot bowl two in a row, so tap Naveen.', 'do': [(0.8, ('tap_text', 'Naveen'))], 'hold': 0.8},
                {'say': 'The first time someone bowls, Haraan asks how they bowl. Pace, or spin. I will say pace.', 'do': [(1.0, ('tap_text', 'Pace'))], 'hold': 1.0},
                {'say': 'And if a bowler has to come off in the middle of an over, tap Change, next to Bowling. It asks why, so the scorecard tells the truth.',
                 'do': [(3.4, ('point', 417, 1095, 1.4))]},
            ],
        },
        {
            'step': 'STOPPAGES', 'title': 'Rain, and the end', 'prog': 6,
            'bullets': ['**Flag** → Pause for now', 'Viewers see **your words**', '**End match** for good'],
            'reveal': [1, 1, 2, 2, 2, 3, 3],
            'expect': 'BALL', 'stay': STOP,
            'lines': [
                {'say': 'Rain? Tap the flag, at the top.', 'do': [(1.2, ('tap', *FLAG))], 'hold': 0.6},
                {'say': 'Pause for now. Pick what happened, or type it. Like, rain, back by six fifteen.', 'do': [(1.8, ('tap', 132, 1911))]},
                {'say': 'Viewers see exactly what you write. The match stays live, and the next ball carries on from here.',
                 'do': [(1.0, ('point', 636, 2328, 1.6))]},
                {'say': 'Tap Pause match.', 'do': [(0.6, ('tap', 636, 2586))], 'hold': 1.2},
                {'say': 'When the rain stops, tap Resume play.', 'do': [(0.3, ('tap_text', 'Resume play'))], 'hold': 1.4},
                {'say': 'And if it is called off, the same flag has End match. Pick the result. Runs and wickets still count, and it cannot be reopened.',
                 'do': [(1.6, ('tap', *FLAG)), (3.3, ('tap', 921, 1653)), (5.4, ('point', 636, 1690, 1.6))]},
                {'say': 'Tap End match for good.', 'do': [(0.9, ('tap', 636, 2586))], 'hold': 2.6},
            ],
        },
        {
            'kind': 'title', 'title_html': 'BALL, then<br><em>what happened.</em>',
            'sub': 'Next: **Ep. 05 — live ball tracking.**',
            'lines': [
                {'say': 'That is scoring. Ball, then what happened. The extra plus run box for wide plus one. Out, for wickets. Confirm, at the end of the over. And Undo, when you fumble.'},
                {'say': 'Next video: a second phone on a tripod, and the speed of every ball. Subscribe, so you do not miss it.', 'hold': 1.0},
            ],
        },
    ],
}

if __name__ == '__main__':
    main(EP)
