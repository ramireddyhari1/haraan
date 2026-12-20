"""Double-exposure plate: the arms-crossed portrait as a silhouette, with the
batting photo (player + field + hills) exposed into the shirt. The face stays
pure portrait; the scene takes over below the chin. Mono, mapped navy -> paper.
Writes dx-plate.png (1080x1920).

Usage: PHOTO_DIR=<folder with 3.jpg> python -I double_exposure.py
"""
import os
import numpy as np
from PIL import Image, ImageFilter

HERE = os.path.dirname(os.path.abspath(__file__))
PHOTOS = os.environ['PHOTO_DIR']
W, H = 1080, 1920


def gray(im):
    a = np.asarray(im.convert('RGB'), np.float32) / 255
    return a @ np.array([.5, .4, .1], np.float32)


def levels(x, lo, hi):
    return np.clip((x - lo) / (hi - lo), 0, 1)


# portrait silhouette
por = Image.open(os.path.join(HERE, 'c-captain.png'))
s = 940 / por.width
por = por.resize((940, round(por.height * s)), Image.LANCZOS)
px, py = 70, 250
P = np.ones((H, W), np.float32)
A = np.zeros((H, W), np.float32)
pg = gray(por)
pa = np.asarray(por.getchannel('A'), np.float32) / 255
ph = min(por.height, H - py)
P[py:py + ph, px:px + 940] = levels(pg[:ph], 0.05, 0.85)
A[py:py + ph, px:px + 940] = pa[:ph]

# scene: the field from the arms-crossed photo with the player inpainted out,
# plus the batting cutout standing in it
import cv2
from rembg import remove, new_session
src = Image.open(os.path.join(PHOTOS, '8.jpg')).convert('RGB')
small = src.resize((src.width // 3, src.height // 3))
msk = remove(small, session=new_session('isnet-general-use'), only_mask=True).filter(ImageFilter.MaxFilter(15))
land = cv2.inpaint(np.asarray(small)[:, :, ::-1].copy(), (np.asarray(msk) > 30).astype(np.uint8) * 255, 25, cv2.INPAINT_TELEA)
land = Image.fromarray(land[:, :, ::-1]).resize(src.size, Image.BICUBIC).filter(ImageFilter.GaussianBlur(2))
ls = 1180 / land.width
land = land.resize((1180, round(land.height * ls)), Image.LANCZOS)
S = np.ones((H, W), np.float32)
lg = levels(gray(land), 0.22, 0.86) ** 1.25
ly = 840 - round(860 * ls)              # tree line (~y 860 in the photo) lands at the shoulders
for y in range(H):
    r = y - ly
    if 0 <= r < lg.shape[0]:
        S[y] = lg[r, 50:50 + W]
bat = Image.open(os.path.join(HERE, 'c-bat-nat.png'))
bw_ = 470 / bat.width
bat = bat.resize((470, round(bat.height * bw_)), Image.LANCZOS)
bg_ = levels(gray(bat), 0.04, 0.9)
ba = np.asarray(bat.getchannel('A'), np.float32) / 255
bx, by = 300, 880
bh = min(bat.height, H - by)
S[by:by + bh, bx:bx + 470] = S[by:by + bh, bx:bx + 470] * (1 - ba[:bh]) + bg_[:bh] * ba[:bh]

# blend: below the chin the scene is screened into the dark shirt
yy = np.mgrid[0:H, 0:W][0].astype(np.float32)
chin = py + round(520 * s)
m = np.clip((yy - chin) / 200, 0, 1)
scr = 1 - (1 - P) * (1 - S)
inside = P * (1 - m) + (scr * 0.2 + S * 0.8) * m
# soften the silhouette edge
A = np.asarray(Image.fromarray((A * 255).astype(np.uint8)).filter(ImageFilter.GaussianBlur(1.5)), np.float32) / 255
# shoulders dissolve upward into paper where the scene is sky
out = 1 * (1 - A) + inside * A

# tone map: navy shadows -> warm paper highlights
navy = np.array([13, 27, 61], np.float32) / 255
paper = np.array([246, 244, 239], np.float32) / 255
rgb = navy + (paper - navy) * out[..., None] ** 0.9
Image.fromarray((rgb * 255).astype(np.uint8)).save(os.path.join(HERE, 'dx-plate.png'))
print('dx-plate.png')
