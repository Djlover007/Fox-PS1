# Bedient Fox PS1 im Android-Emulator: Demo starten, laufen, springen, speichern, laden, beenden.
import subprocess, time, re, os, sys, html
os.makedirs('ergebnis', exist_ok=True); PK = 'de.foxps1.app'
def adb(*a, raw=False):
    r = subprocess.run(['adb', *a], capture_output=True); return r.stdout if raw else r.stdout.decode('utf-8', 'replace')
def bild(n): open(f'ergebnis/{n}.png', 'wb').write(adb('exec-out', 'screencap', '-p', raw=True))
def ui():
    adb('shell', 'uiautomator', 'dump', '/sdcard/u.xml'); return html.unescape(adb('shell', 'cat', '/sdcard/u.xml'))
def tipp(t, warte=30):
    e = time.time() + warte
    while time.time() < e:
        m = re.search(r'(?:text|content-desc)="[^"]*' + re.escape(t) + r'[^"]*"[^>]*?bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', ui())
        if m: a = list(map(int, m.groups())); adb('shell', 'input', 'tap', str((a[0]+a[2])//2), str((a[1]+a[3])//2)); print('getippt:', t); return True
        time.sleep(1)
    print('NICHT GEFUNDEN:', t); return False
ok = True
def pruef(n, b):
    global ok; ok &= bool(b); print(('OK   ' if b else 'FEHLER ') + n)
try:
    print(adb('install', '-r', 'android/app/build/outputs/apk/debug/app-debug.apk')); adb('shell', 'settings', 'put', 'secure', 'immersive_mode_confirmations', 'confirmed'); adb('logcat', '-c')
    adb('shell', 'am', 'start', '-n', PK + '/.MainActivity'); time.sleep(8); bild('1-start')
    pruef('Demo antippen', tipp('Fox Demo')); time.sleep(12); bild('2-spiel')
    pruef('Spielprozess laeuft', adb('shell', 'pidof', PK + ':spiel').strip())
    w, h = map(int, re.search(r'(\d+)x(\d+)', adb('shell', 'wm', 'size')).groups()); W, H = max(w, h), min(w, h); d = int(re.search(r'(\d+)', adb('shell', 'wm', 'density')).group(1)) / 160
    u = min(H / 360, 1.6 * d); x = (18 + 68 + 14 + 45) * u; y = H - (18 + 68) * u
    adb('shell', 'input', 'swipe', str(int(x)), str(int(y)), str(int(x)+2), str(int(y)), '1500'); time.sleep(1); bild('3-gelaufen')
    adb('shell', 'input', 'keyevent', 'BACK'); time.sleep(2); bild('4-menue')
    pruef('Speichern-Menue', tipp('Spielstand speichern')); pruef('Platz 1', tipp('Platz 1')); time.sleep(2)
    adb('shell', 'input', 'keyevent', 'BACK'); time.sleep(1)
    pruef('Laden-Menue', tipp('Spielstand laden')); time.sleep(1); bild('5-laden'); pruef('Platz 1 laden', tipp('Platz 1')); time.sleep(2); bild('6-geladen')
    adb('shell', 'input', 'keyevent', 'BACK'); time.sleep(1); pruef('Beenden', tipp('Speichern und beenden')); time.sleep(4); bild('7-sammlung')
    pruef('Weiterspielen', tipp('Weiterspielen')); time.sleep(8); bild('8-weiter')
    adb('shell', 'input', 'keyevent', 'BACK'); time.sleep(1); pruef('Beenden 2', tipp('Speichern und beenden')); time.sleep(4)
    pruef('Fox Dschungel antippen', tipp('Fox Dschungel')); time.sleep(12); bild('9-titel')
    kx, ky = int(W - 100 * u), int(H - 40 * u); adb('shell', 'input', 'swipe', str(kx), str(ky), str(kx+2), str(ky), '200'); time.sleep(1)
    adb('shell', 'input', 'swipe', str(int(x)), str(int(y)), str(int(x)+2), str(int(y)), '1800'); bild('a-dschungel')
    log = adb('logcat', '-d'); open('ergebnis/log.txt', 'w').write(log[-400000:]); pruef('kein Absturz', 'FATAL' not in log and 'Fatal signal' not in log)
finally:
    print('ERGEBNIS', 'gut' if ok else 'mit Fehlern'); open('ergebnis/ergebnis.txt', 'w').write('gut' if ok else 'fehler')
sys.exit(0 if ok else 1)
