"""Copy fresh phone captures into ./screens/live-*.png with a clean status bar.

The real status bar carries notification icons, network speed and a charging battery — noise that
reads as an unedited screenshot. It is replaced by the colour just below it plus a plain 9:30 / battery.
Usage: python prep_live.py <capture-dir> name1 name2 ...
"""
import os, sys
from PIL import Image, ImageDraw, ImageFont

HERE = os.path.dirname(os.path.abspath(__file__))
FONT = os.path.join(HERE, '..', '..', 'app', 'src', 'main', 'res', 'font', 'plusjakartasans_semibold.ttf')
BAR = 150          # status bar height on the Motorola edge 70 pro (1272x2772)


def clean(src, dst):
    im = Image.open(src).convert('RGB')
    w, _ = im.size
    row = im.crop((0, BAR + 6, w, BAR + 7))
    im.paste(row.resize((w, BAR)), (0, 0))
    lum = sum(im.getpixel((x, BAR // 2))[0] * .3 + im.getpixel((x, BAR // 2))[1] * .59 + im.getpixel((x, BAR // 2))[2] * .11
              for x in range(0, w, 40)) / len(range(0, w, 40))
    ink = (20, 24, 32) if lum > 140 else (255, 255, 255)
    d = ImageDraw.Draw(im)
    d.text((84, 98), '9:30', fill=ink, font=ImageFont.truetype(FONT, 40), anchor='lm')
    # battery: outline + fill + nub
    x, y = w - 150, 98
    d.rounded_rectangle((x, y - 17, x + 62, y + 17), 7, outline=ink, width=3)
    d.rounded_rectangle((x + 6, y - 11, x + 56, y + 11), 4, fill=ink)
    d.rectangle((x + 64, y - 7, x + 69, y + 7), fill=ink)
    # signal bars
    for i in range(4):
        h = 10 + i * 7
        d.rectangle((w - 250 + i * 14, y + 14 - h, w - 250 + i * 14 + 8, y + 14), fill=ink)
    im.save(dst)


if __name__ == '__main__':
    cap = sys.argv[1]
    for n in sys.argv[2:]:
        clean(os.path.join(cap, n + '.png'), os.path.join(HERE, 'screens', f'live-{n}.png'))
        print('cleaned', n)
