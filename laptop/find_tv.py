import socket, struct, time, re
types = ['_googlecast._tcp','_androidtvremote2._tcp','_airplay._tcp','_ipp._tcp','_viziocast._tcp','_amzn-wplay._tcp','_adb-tls-connect._tcp']
def q(n):
    b = b''.join(bytes([len(p)]) + p.encode() for p in (n + '.local').split('.')) + b'\0'
    return b + struct.pack('>HH', 12, 0x8001)
ips = {i[4][0] for i in socket.getaddrinfo(socket.gethostname(), None, socket.AF_INET)}
seen = {}
for ip in ips:
    m = socket.socket(socket.AF_INET, socket.SOCK_DGRAM)
    try: m.bind((ip, 0))
    except OSError: continue
    m.settimeout(0.3)
    pkt = struct.pack('>6H', 0, 0, len(types), 0, 0, 0) + b''.join(q(t) for t in types)
    ss = 'M-SEARCH * HTTP/1.1\r\nHOST: 239.255.255.250:1900\r\nMAN: "ssdp:discover"\r\nMX: 2\r\nST: ssdp:all\r\n\r\n'.encode()
    end = time.time() + 7; nxt = 0
    while time.time() < end:
        if time.time() > nxt:
            try: m.sendto(pkt, ('224.0.0.251', 5353)); m.sendto(ss, ('239.255.255.250', 1900))
            except OSError: break
            nxt = time.time() + 2.5
        try: d, a = m.recvfrom(9000)
        except OSError: continue
        if d.startswith(b'HTTP'):
            for l in d.decode('latin1').splitlines():
                if l.upper().startswith(('SERVER', 'LOCATION')): seen.setdefault(a[0], set()).add(l)
        else:
            for t in re.findall(rb'[\x20-\x7e]{4,}', d): seen.setdefault(a[0], set()).add('mdns ' + t.decode())
print('own ips', len(ips))
for k, v in seen.items():
    print(k)
    for x in sorted(v): print('   ', x[:160])
if not seen: print('nothing answered')
