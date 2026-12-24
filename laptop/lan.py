import socket, subprocess, re, ipaddress
from concurrent.futures import ThreadPoolExecutor
u = socket.socket(socket.AF_INET, socket.SOCK_DGRAM); u.connect(('192.0.2.1', 9)); me = u.getsockname()[0]
if not ipaddress.ip_address(me).is_private: raise SystemExit('not a private network, stopping')
net = ipaddress.ip_network(me + '/24', strict=False)
ports = {8008:'cast', 8009:'cast', 8443:'cast-tls', 6466:'androidtv-remote', 6467:'androidtv-pair', 5555:'adb', 8001:'samsung', 8002:'samsung', 3000:'lg-webos', 3001:'lg-webos', 7000:'airplay', 8060:'roku', 80:'http', 9100:'print'}
def ping(ip):
    r = subprocess.run(['ping', '-n', '1', '-w', '700', str(ip)], capture_output=True, text=True)
    return 'TTL=' in r.stdout
hosts = [h for h in net.hosts() if str(h) != me]
with ThreadPoolExecutor(32) as ex: up = {str(h) for h, ok in zip(hosts, ex.map(ping, hosts)) if ok}
arp = dict(re.findall(r'(\d+\.\d+\.\d+\.\d+)\s+([0-9a-f]{2}(?:-[0-9a-f]{2}){5})', subprocess.run(['arp', '-a', '-N', me], capture_output=True, text=True).stdout))
cand = {ip for ip in up | set(arp) if ipaddress.ip_address(ip) in net and not ip.endswith('.255')}
def tcp(a):
    ip, p = a
    c = socket.socket(); c.settimeout(1.2)
    try: c.connect((ip, p)); return a
    except OSError: return None
    finally: c.close()
with ThreadPoolExecutor(32) as ex: op = [x for x in ex.map(tcp, [(i, p) for i in cand for p in ports]) if x]
print('me', me, 'devices', len(cand))
for ip in sorted(cand, key=ipaddress.ip_address):
    mac = arp.get(ip, '?')
    rnd = ' (randomised MAC)' if mac != '?' and int(mac[:2], 16) & 2 else ''
    print(ip, mac[:8] + rnd, 'ping' if ip in up else 'arp-only', [f'{p}:{ports[p]}' for i, p in op if i == ip])
for ip in {i for i, p in op if p == 8008}:
    try:
        import urllib.request; print(urllib.request.urlopen(f'http://{ip}:8008/setup/eureka_info?params=name,device_info,build_info', timeout=4).read().decode()[:900])
    except Exception as e: print(ip, 'info failed', e)
