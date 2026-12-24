import sys
from PIL import Image, ImageDraw, ImageFont
W, H = 2480, 3508
im = Image.new('L', (W, H), 255); d = ImageDraw.Draw(im)
F = lambda n, f='arial.ttf': ImageFont.truetype('C:/Windows/Fonts/' + f, n)
d.rectangle((120, 120, W-120, H-120), outline=0, width=5)
d.text((W//2, 260), 'Printer Test Page', font=F(120, 'arialbd.ttf'), fill=0, anchor='mm')
d.text((W//2, 380), 'HP LaserJet P1007  -  24 December 2026', font=F(52), fill=0, anchor='mm')
y = 500
d.text((220, y), '1. Text sharpness', font=F(56, 'arialbd.ttf'), fill=0); y += 90
for n in (28, 36, 46, 60):
    d.text((220, y), 'The quick brown fox jumps over the lazy dog 0123456789', font=F(n), fill=0); y += n + 28
d.text((220, y), '2. Grey shades (each step should differ)', font=F(56, 'arialbd.ttf'), fill=0); y += 90
for i in range(11):
    x = 220 + i*185; d.rectangle((x, y, x+185, y+220), fill=round(255 - i*25.5), outline=0)
    d.text((x+92, y+255), f'{i*10}%', font=F(36), fill=0, anchor='mm')
y += 350
d.text((220, y), '3. Even toner (look for white streaks or pale patches)', font=F(56, 'arialbd.ttf'), fill=0); y += 90
d.rectangle((220, y, 2255, y+330), fill=150); y += 420
d.text((220, y), '4. Fine lines', font=F(56, 'arialbd.ttf'), fill=0); y += 90
for i in range(60):
    x = 220 + i*34; d.line((x, y, x, y+200), fill=0, width=1 + i//12)
y += 290
d.text((220, y), '5. Size check: this bar should measure 10 cm', font=F(56, 'arialbd.ttf'), fill=0); y += 110
L = round(100/25.4*300)
d.line((220, y+30, 220+L, y+30), fill=0, width=6)
for k in range(11):
    x = 220 + round(k*L/10); d.line((x, y, x, y+60), fill=0, width=5)
im.save(sys.argv[1], dpi=(300, 300)); print('end y', y)
