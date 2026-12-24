"""read_page.py job.prn: lists the records in a LaserJet P1007 print job"""
import sys, struct
b = open(sys.argv[1], 'rb').read()
o = b.find(b',XQX') + 4
names = {1:'START_DOC',2:'END_DOC',3:'START_PAGE',4:'END_PAGE',5:'START_PLANE',6:'END_PLANE',7:'JBIG_BIH',8:'JBIG_BID'}
n = 0
while o + 8 <= len(b) and n < 40:
    t, c = struct.unpack('>II', b[o:o+8]); 
    if t not in names: print('stop at', o, hex(t), b[o:o+40]); break
    o += 8; items = []
    if t in (7, 8): o += c; items = [f'{c} bytes']
    else:
        for _ in range(c):
            k, l = struct.unpack('>II', b[o:o+8]); v = b[o+8:o+8+l]; o += 8 + l
            items.append(f'{k:x}={int.from_bytes(v, "big") if l <= 4 else v.hex()}')
    print(names[t], ' '.join(items)[:260]); n += 1
