"""join_long_page.py top.png bottom.png out.png

Joins two scans of one long page. Both must be the same way up and share a good part of the page.
Small patches of the first scan are looked up in the second, a slight turn or shift between them is worked out,
and the two are blended across a narrow strip.
"""
import sys
import numpy as np
from PIL import Image


def match(big, patch):
    """Best place for patch inside big, as x, y and a score up to 1."""
    H, W = big.shape
    h, w = patch.shape
    t = patch - patch.mean()
    num = np.fft.irfft2(np.fft.rfft2(big) * np.conj(np.fft.rfft2(t, (H, W))), (H, W))[:H - h + 1, :W - w + 1]

    def box(m):
        c = np.pad(m.cumsum(0).cumsum(1), ((1, 0), (1, 0)))
        return c[h:, w:] - c[:-h, w:] - c[h:, :-w] + c[:-h, :-w]

    s = num / np.sqrt(np.maximum(box(big * big) - box(big) ** 2 / (h * w), 1) * max((t ** 2).sum(), 1))
    y, x = np.unravel_index(s.argmax(), s.shape)
    return x, y, s[y, x]


def join(A, B):
    a, b = (np.asarray(i.convert('L'), float) for i in (A, B))
    k = 8
    sa, sb = (np.asarray(i.convert('L').resize((i.width // k, i.height // k), Image.BOX), float) for i in (A, B))

    # rough shift: the strip of the first scan that is found best in the second
    wide = np.pad(sb, 20, constant_values=255)
    best = max((match(wide, sa[y:y + 50, 30:-30]) + (y,) for y in range(sa.shape[0] // 3, sa.shape[0] - 55, 25)), key=lambda m: m[2])
    dx, dy = (best[0] - 50) * k, (best[1] - 20 - best[3]) * k
    if best[2] < 0.4 or dy >= 0:
        raise SystemExit('The two scans do not seem to share enough of the page.')

    # exact places of many small patches
    P, R, src, dst = 90, 60, [], []
    for y in range(P + R - dy, a.shape[0] - P, 130):
        for x in range(P + R + abs(dx), a.shape[1] - P - R - abs(dx), 130):
            t = a[y - P:y + P, x - P:x + P]
            w = b[y + dy - P - R:y + dy + P + R, x + dx - P - R:x + dx + P + R]
            if t.shape != (2 * P, 2 * P) or w.shape != (2 * (P + R),) * 2 or t.std() < 18:
                continue
            i, j, s = match(w, t)
            if s > 0.7 and 0 < i < 2 * R and 0 < j < 2 * R:
                src.append((x, y))
                dst.append((x + dx - R + i, y + dy - R + j))
    if len(src) < 6:
        raise SystemExit('Too few matching places. Scan again with more overlap.')

    # one turn, shift and scale that fits them, ignoring the odd ones out
    src, dst = np.array(src, float), np.array(dst, float)
    X, keep = np.c_[src, np.ones(len(src))], np.ones(len(src), bool)
    for _ in range(6):
        M = np.linalg.lstsq(X[keep], dst[keep], rcond=None)[0]
        e = np.hypot(*(X @ M - dst).T)
        keep = e < max(3, 2.5 * np.median(e[keep]))

    W, H, white = A.width, A.height - dy, (255,) * 3
    seam = int(np.median(src[keep][:, 1]))
    ra = np.asarray(A.convert('RGB').transform((W, H), Image.AFFINE, (1, 0, 0, 0, 1, 0), fillcolor=white), float)
    rb = np.asarray(B.convert('RGB').transform((W, H), Image.AFFINE, M.T.ravel().tolist(), Image.BICUBIC, fillcolor=white), float)
    f = np.clip((np.arange(H) - (seam - 20)) / 40, 0, 1)[:, None, None]
    print(f'{keep.sum()} matching places, typical error {np.median(e[keep]):.2f} dots, page is {W} x {H}')
    return Image.fromarray(np.clip(ra * (1 - f) + rb * f, 0, 255).astype('uint8'))


if __name__ == '__main__':
    join(Image.open(sys.argv[1]), Image.open(sys.argv[2])).save(sys.argv[3], dpi=(300, 300))
