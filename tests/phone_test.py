"""Taps through the whole app on an EMULATOR and checks each step.

  python tests/phone_test.py build/CablePrint.apk out --name small --size 720x1280 --density 320 --font 1.3 --night no

It clears the app's data and changes display settings, so it refuses to run on a real phone.
"""
import argparse, os, re, subprocess, sys, time, xml.etree.ElementTree as ET

APP, FOLDER = 'home.cableprint', '/sdcard/Download/Cable Print'
p = argparse.ArgumentParser(); p.add_argument('apk'); p.add_argument('out'); p.add_argument('--helper', help='PhoneTest.apk from build.ps1 -PhoneTest'); p.add_argument('--name', default='default'); p.add_argument('--size'); p.add_argument('--density'); p.add_argument('--font', default='1.0'); p.add_argument('--night', default='no')
a = p.parse_args(); os.makedirs(a.out, exist_ok=True); bad = []


def adb(*c, raw=False, t=60):
    r = subprocess.run(['adb', *c], capture_output=True, timeout=t)
    return r.stdout if raw else (r.stdout + r.stderr).decode('utf-8', 'replace')


def sh(c): return adb('shell', c)


def ok(what, good):
    print(('ok     ' if good else 'WRONG  ') + a.name + ': ' + what, flush=True)
    if not good: bad.append(what); shot('wrong%d' % len(bad))
    return good


def shot(n): open(os.path.join(a.out, f'{a.name}-{n}.png'), 'wb').write(adb('exec-out', 'screencap', '-p', raw=True))


def tree(everything=False):
    for _ in range(4):
        sh('uiautomator dump /sdcard/u.xml'); x = sh('cat /sdcard/u.xml')
        try: t = list(ET.fromstring(x[x.index('<?xml'):]).iter('node'))
        except (ValueError, ET.ParseError): time.sleep(1); continue
        stuck = next((n for n in t if n.get('resource-id') == 'android:id/aerr_wait'), None)
        if stuck is None: return [n for n in t if everything or n.get('package') == APP]
        title = next((n.get('text') for n in t if n.get('resource-id') == 'android:id/alertTitle'), ''); print(f'note   {a.name}: Android says "{title}"', flush=True)
        if 'Cable Print' in title: ok('the app keeps responding', False)
        b = box(stuck); sh(f'input tap {(b[0] + b[2]) // 2} {(b[1] + b[3]) // 2}'); time.sleep(2)      # a slow virtual phone's own trouble: choose Wait
    return []


def box(n): return list(map(int, re.findall(r'-?\d+', n.get('bounds'))))
def words(n): return (n.get('content-desc') or '') + ' | ' + (n.get('text') or '')


def find(label, t):
    return next((n for n in t if label in (n.get('content-desc'), n.get('text'))), None) or next((n for n in t if label.lower() in words(n).lower()), None)


def wait(label, secs=12):
    end = time.time() + secs
    while True:
        t = tree(); n = find(label, t)
        if n is not None or time.time() > end: return n, t


def tap(label, secs=12, hold=0):
    n, _ = wait(label, secs)
    if n is None: ok(f'"{label}" is on the screen', False); return False
    b = box(n); x, y = (b[0] + b[2]) // 2, (b[1] + b[3]) // 2; sh(f'input swipe {x} {y} {x} {y} {hold}' if hold else f'input tap {x} {y}'); time.sleep(0.8); return True


def sees(label, secs=12): return ok(f'shows "{label}"', wait(label, secs)[0] is not None)


def fits(where):
    """Everything on the screen is inside it, and every button is big enough for a finger."""
    t = tree(); d = int(re.findall(r'\d+', sh('wm density'))[-1]) / 160; W, H = map(int, re.findall(r'(\d+)x(\d+)', sh('wm size'))[-1]); small, out = [], []
    moving = [box(n) for n in t if n.get('scrollable') == 'true']
    for n in t:
        b = box(n); inside = any(m[0] <= b[0] and m[2] >= b[2] and m[1] <= b[1] and m[3] >= b[3] for m in moving)
        if b[0] < 0 or b[1] < 0 or b[2] > W or b[3] > H: out.append(words(n))
        if n.get('clickable') == 'true' and not inside and min(b[2] - b[0], b[3] - b[1]) < 47 * d: small.append(words(n) + str(b))
    ok(f'{where}: nothing off the screen {out[:3] or ""}', not out); ok(f'{where}: buttons are finger sized {small[:3] or ""}', not small)


def pick(name):
    """Chooses a file from Downloads in Android's own file picker."""
    def press(label, secs):
        end = time.time() + secs
        while time.time() < end:
            n = next((n for n in tree(True) if n.get('package') != APP and label in (n.get('text'), n.get('content-desc'))), None)
            if n is not None: b = box(n); sh(f'input tap {(b[0] + b[2]) // 2} {(b[1] + b[3]) // 2}'); time.sleep(1.5); return True
        return False
    return press(name, 8) or (press('Show roots', 8) and press('Downloads', 8) and press(name, 12)) or (press('Downloads', 4) and press(name, 12))


def back(): sh('input keyevent KEYCODE_BACK'); time.sleep(0.6)


if 'ranchu' not in sh('getprop ro.hardware') and 'goldfish' not in sh('getprop ro.hardware'): sys.exit('This test erases app data, so it only runs on an emulator.')
adb('root'); time.sleep(2); adb('wait-for-device'); sh('settings put global hidden_api_policy 1; settings put global hide_error_dialogs 1; input keyevent KEYCODE_WAKEUP; wm dismiss-keyguard')
if a.size: sh(f'wm size {a.size}')
if a.density: sh(f'wm density {a.density}')
sh(f'settings put system font_scale {a.font}; cmd uimode night {a.night}'); adb('uninstall', APP); sh(f"rm -rf '{FOLDER}'; logcat -c; logcat -b crash -c")
android = sh('getprop ro.build.version.release').strip(); print(f'== {a.name}: Android {android}, {a.size or "own size"}, text {a.font}, dark {a.night}')
for _ in range(20):          # a virtual phone is still busy for a while after it says it is ready
    if float((sh('cat /proc/loadavg').split() or ['0'])[0]) < 6: break
    time.sleep(3)
ok('installs', 'Success' in adb('install', '-r', a.apk, t=120))
sh(f'am start -W -n {APP}/.MainActivity'); sees('No pages yet', 25); fits('empty screen'); shot('1-empty')
# place a scan the way the scanner would, then reopen
here = os.path.dirname(os.path.abspath(__file__)); sh(f'am force-stop {APP}'); adb('push', os.path.join(here, 'data', 'tilted_page.jpg'), '/data/local/tmp/p.jpg')
home = f'/data/data/{APP}/files/pages'; sh(f'rm -f {home}/pages.json; cp /data/local/tmp/p.jpg {home}/1001.jpg; chown $(stat -c %u:%g {home}) {home}/1001.jpg; restorecon {home}/1001.jpg; rm /data/local/tmp/p.jpg'); sh(f'am start -W -n {APP}/.MainActivity')
sees('Page 1', 25); sees('Options for page 1'); fits('main screen'); time.sleep(1); shot('2-main')
tap('Page 1'); sees('Straighten dial'); fits('editor'); tap('Auto'); time.sleep(1); t = tree(); deg = next((n.get('text') for n in t if (n.get('text') or '').endswith('\u00b0')), ''); ok(f'finds the tilt by itself ({deg.replace(chr(0x2212), "-")})'.encode('ascii', 'replace').decode(), re.sub(r'[^\d.]', '', deg) in ('3.8', '3.9', '4.0', '4.1', '4.2')); shot('3-editor')
tap('Adjust'); tap('Clean'); sees('Brightness'); fits('adjust'); shot('4-adjust'); tap('Cover'); n, _ = wait('Page preview'); b = box(n) if n is not None else [0, 0, 9, 9]; sh(f'input swipe {b[0] + (b[2] - b[0]) // 3} {b[1] + (b[3] - b[1]) // 3} {b[0] + (b[2] - b[0]) // 2} {b[1] + (b[3] - b[1]) // 2} 300'); fits('cover'); shot('5-cover'); tap('Done'); sees('Options for page 1', 20)
tap('Save'); fits('save sheet'); shot('6-save'); tap('Save to phone'); sees('Saved in Downloads', 15); shot('7-saved'); tap('Save'); tap('Save to phone'); sees('Already saved', 15); files = [f for f in sh(f"ls '{FOLDER}'").split('\n') if '.pdf' in f]; ok('one PDF is in Downloads, not two', len(files) == 1)
i = re.findall(r'_id=(\d+)', sh('content query --uri content://media/external/downloads --projection _id')); sh(f'am start -a android.intent.action.SEND -t application/pdf --eu android.intent.extra.STREAM content://media/external/downloads/{i[-1] if i else 0} -n {APP}/.MainActivity'); sees('Page 2', 20)
tap('Page 1', hold=900); tap('Page 2'); sees('2 chosen'); fits('choosing'); shot('8-choosing'); tap('Put on one page'); sees('Page 3', 25)
tap('AI edit'); sees('Edit 3 pages with AI'); fits('AI sheet'); shot('9-ai'); back(); tap('Print'); sees('Front and back'); fits('print sheet'); shot('10-print')
(n, _) = wait('Print'); t = tree(); c = [box(x) for x in t if x.get('text') == 'Print' and 'Button' in (x.get('class') or '')]
if c: sh(f'input tap {(c[-1][0] + c[-1][2]) // 2} {(c[-1][1] + c[-1][3]) // 2}'); sees('Connect the LaserJet first')
tap('More'); tap('How to connect'); sees('OTG adapter'); fits('connect help'); shot('11-connect'); back(); tap('More'); tap('Printer start-up file'); sees('Choose the file'); fits('start-up file help'); shot('12-startup')
fake = os.path.join(a.out, 'fake-startup.tmp'); open(fake, 'wb').write(b'20260101\x7fELF' + bytes(5000) + b'LaserJet P1005' + bytes(5000))     # made up, not HP's file
adb('push', fake, '/sdcard/Download/P1005.IMG'); sh('am broadcast -a android.intent.action.MEDIA_SCANNER_SCAN_FILE -d file:///sdcard/Download/P1005.IMG'); tap('Choose the file'); ok('the file picker offers the start-up file', pick('P1005.IMG')); sees('start-up file added', 15); shot('13-added')
tap('More'); tap('Printer start-up file'); sees('Replace the file'); back(); sh(f'rm /sdcard/Download/P1005.IMG /data/data/{APP}/files/startup.bin')
if a.helper:
    there = f'/sdcard/Android/data/{APP}/files/P1005.IMG'; adb('unroot'); time.sleep(3); adb('wait-for-device')     # copy it the way a person would, without administrator rights
    adb('push', fake, there); os.remove(fake); print('note   ' + a.name + ': ' + sh(f'ls -l {there}').strip()); adb('root'); time.sleep(3); adb('wait-for-device')
    ok('helper installs', 'Success' in adb('install', '-r', a.helper, t=120)); out = adb('shell', 'am instrument -w home.cableprint.test/home.cableprint.OnPhone', t=180); lines = re.findall(r'(?m)^(?:INSTRUMENTATION_RESULT: report=)?(ok|WRONG) (.*)$', out.replace('\r', ''))
    for good, what in lines: ok(what, good == 'ok')
    if any(g != 'ok' for g, _ in lines): print(sh('logcat -d -s CablePrint TestRunner AndroidRuntime | tail -30'))
    if len(lines) < 5: ok('the test page can be made', False); print(out[-1500:])
    for f in ('testpage.jpg', 'testpage.prn'): open(os.path.join(a.out, f'{a.name}-{f}'), 'wb').write(adb('exec-out', f'cat /data/data/{APP}/cache/{f}', raw=True))
frozen = [l for l in sh('logcat -b events -d').split('\n') if 'am_anr' in l]; ok('never froze', not any(APP in l for l in frozen)); print(f'note   {a.name}: {len(frozen)} freezes in the virtual phone itself')
crash = sh('logcat -b crash -d'); ok('never crashed', APP not in crash)
if APP in crash: print(crash[-3000:])
sh('wm size reset; wm density reset; settings put system font_scale 1.0'); print('ALL AS EXPECTED' if not bad else f'{len(bad)} WRONG: ' + '; '.join(bad)); sys.exit(1 if bad else 0)