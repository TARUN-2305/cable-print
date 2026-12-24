"""finish.py in.bmp out_base tilt_ccw_deg turn(0/90/180/270 ccw) [l t r b crop as fractions, applied after rotation]"""
import sys, os
from PIL import Image
src, base, tilt, turn = sys.argv[1], sys.argv[2], float(sys.argv[3]), int(sys.argv[4])
im = Image.open(src).convert('RGB')
if tilt: im = im.rotate(tilt, resample=Image.BICUBIC, fillcolor=(255, 255, 255))
if turn: im = im.rotate(turn, expand=True)
if len(sys.argv) > 5:
    f = [float(x) for x in sys.argv[5:9]]
    W, H = im.size
    im = im.crop((int(f[0]*W), int(f[1]*H), int(f[2]*W), int(f[3]*H)))
im.save(base + '.png', dpi=(300, 300))
im.save(base + '.jpg', quality=93, dpi=(300, 300))
im.save(base + '.pdf', resolution=300, quality=93)
for e in ('.png', '.jpg', '.pdf'): print(base + e, os.path.getsize(base + e)//1024, 'KB')
print(im.size)
im.thumbnail((1500, 1500)); im.save(base + '_check.png')
