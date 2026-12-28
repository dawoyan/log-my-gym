"""Runs the built app on an emulator: a free training from start to finish, with the app killed in the middle."""
import re, subprocess, sys, time, xml.etree.ElementTree as ET
PKG = 'com.dawoyan.trainme'
def adb(*a, ok=True):
    r = subprocess.run(['adb', *a], capture_output=True, text=True)
    if ok and r.returncode: raise SystemExit(f'::error::adb {a}: {r.stderr[:300]}')
    return r.stdout
def screen():
    for _ in range(8):
        adb('shell', 'uiautomator', 'dump', '/sdcard/w.xml', ok=False)
        x = adb('shell', 'cat', '/sdcard/w.xml', ok=False)
        if '<hierarchy' in x: return [n.attrib for n in ET.fromstring(x[x.index('<?xml') if '<?xml' in x else 0:]).iter('node')]
        time.sleep(1)
    return []
def texts(): return [n['text'] for n in screen() if n.get('text')]
def shot(name): open(f'shots/{name}.png', 'wb').write(subprocess.run(['adb', 'exec-out', 'screencap', '-p'], capture_output=True).stdout)
def fail(m):
    shot('fail'); log = adb('logcat', '-d', '-s', 'AndroidRuntime:E')
    print(f'::error::{m} | screen: {texts()[:25]} | {log[-1200:]}'.replace('\n', ' / ')); sys.exit(1)
def center(n): x1, y1, x2, y2 = map(int, re.findall(r'\d+', n['bounds'])); return str((x1+x2)//2), str((y1+y2)//2)
def tap(start, tries=8):
    for i in range(tries):
        for n in screen():
            if n.get('text', '').startswith(start):
                adb('shell', 'input', 'tap', *center(n)); time.sleep(1.5); return
        if i >= 2: adb('shell', 'input', 'swipe', '500', '1500', '500', '900', '300')
        time.sleep(1)
    fail(f'no "{start}"')
def field(i): return [n for n in screen() if n['class'].endswith('EditText')][i]
def type_in(i, value):
    adb('shell', 'input', 'tap', *center(field(i))); time.sleep(1.5)
    adb('shell', 'input', 'keycombination', '113', '29'); adb('shell', 'input', 'keyevent', '67'); adb('shell', 'input', 'text', value); time.sleep(1)
def see(part, what):
    for _ in range(6):
        t = texts()
        if any(part in x for x in t): print('ok', what); return
        time.sleep(1)
    fail(f'{what}: "{part}" not shown')
def start(): adb('shell', 'am', 'start', '-W', '-n', f'{PKG}/.MainActivity'); time.sleep(4)

adb('root'); time.sleep(3); adb('wait-for-device')
adb('shell', 'settings', 'put', 'global', 'hide_error_dialogs', '1'); time.sleep(20)
if 'Wait' in texts(): tap('Wait')
start(); adb('shell', 'am', 'force-stop', PKG)
d = f'/data/data/{PKG}/shared_prefs'
open('train.xml', 'w').write('<?xml version="1.0" encoding="utf-8" standalone="yes" ?><map><boolean name="registered" value="true" /><string name="name">Test</string><boolean name="ru" value="false" /><string name="trainees">[]</string></map>')
adb('push', 'train.xml', '/data/local/tmp/train.xml')
adb('shell', f'mkdir -p {d}; cp /data/local/tmp/train.xml {d}/train.xml; chown -R $(stat -c %u:%g /data/data/{PKG}) {d}; chmod 660 {d}/train.xml; restorecon -R {d}')
start(); tap('Training'); shot('1-home'); tap('Start free training')
type_in(0, 'pull-up'); tap('Pull-ups'); see('Log set 1', 'exercise opened'); see('+ Add weight', 'weight hidden for pull-ups')
type_in(0, '10'); tap('✓ Log set 1'); see('Log set 2', 'first set logged, screen stays'); shot('2-first-set')
adb('shell', 'input', 'keyevent', 'HOME'); time.sleep(2); adb('shell', 'am', 'force-stop', PKG); start()
see('Log set 2', 'after closing the app it opens on the same exercise')
type_in(0, '8'); tap('✓ Log set 2'); see('Log set 3', 'second set')
type_in(0, '7'); tap('✓ Log set 3'); see('Log set 4', 'third set'); shot('3-three-sets')
tap('Back to training'); see('3 × 10-8-7', 'overview shows the sets'); shot('4-overview')
tap('Pull-ups'); see('Log set 4', 'reopened for the next set')
adb('shell', 'input', 'keyevent', 'BACK'); see('Finish training', 'Back goes to the training')
tap('Choose exercise'); type_in(0, 'bench pr'); tap('Bench press'); see('Weight (optional)', 'weight offered for bench press'); shot('5-bench')
type_in(0, '12'); type_in(1, '60'); tap('✓ Log set 1'); see('60 kg', 'set with weight')
tap('Back to training'); tap('Finish training'); tap('FINISH' if any(x == 'FINISH' for x in texts()) else 'Finish'); see('Today’s training results', 'finished'); see('10-8-7', 'result lists the sets'); shot('6-results')
adb('shell', 'am', 'force-stop', PKG); start(); shot('7-calendar'); see('★', 'own training in the calendar')
if 'FATAL' in adb('logcat', '-d', '-s', 'AndroidRuntime:E'): fail('the app crashed')
print('::notice::Emulator test passed')
