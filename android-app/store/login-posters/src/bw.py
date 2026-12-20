"""Editorial B&W for the collage cutouts: red-weighted mono (skin glows), per-image
levels, local contrast ("clarity"), crisp detail, and an alpha fade on the photo's
bottom crop edge so stacked layers never show a hard cut."""
import sys, numpy as np
from PIL import Image, ImageFilter
def blur(x, r):
    return np.asarray(Image.fromarray((np.clip(x,0,1)*255).astype(np.uint8)).filter(ImageFilter.GaussianBlur(r)), np.float32)/255
for name in sys.argv[1:]:
    im = Image.open(name + '.png'); a = np.asarray(im.getchannel('A'), np.float32)/255
    rgb = np.asarray(im.convert('RGB'), np.float32)/255
    L = rgb @ np.array([.52, .40, .08], np.float32)
    m = a > .5
    lo, hi = np.percentile(L[m], 1.5), np.percentile(L[m], 99.3)
    L = np.clip((L - lo) / (hi - lo), 0, 1) * 0.93 + 0.04
    L = L + 0.55 * (L - blur(L, 30))           # clarity
    L = L + 0.6 * (L - blur(L, 1.6))           # detail
    L = np.clip(L, 0, 1); L = L*L*(3-2*L)*0.6 + L*0.4
    h = a.shape[0]; yy = np.arange(h)[:, None] / h
    a = a * np.clip((1 - yy) / 0.16, 0, 1)      # fade the bottom crop edge
    out = np.dstack([L*0.985, L*0.99, L, a]); 
    Image.fromarray((np.clip(out,0,1)*255).astype(np.uint8), 'RGBA').save(name + '-bw.png'); print('bw', name)
