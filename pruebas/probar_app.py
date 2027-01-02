"""Usa Tablaturas JAT como una persona, en un Android simulado, y guarda capturas."""
import subprocess as sp, re, time, os, sys
import xml.etree.ElementTree as ET
os.makedirs('capturas', exist_ok=True); L = open('capturas/resultado.txt', 'w'); mal = 0
def adb(*a, t=90): return sp.run(['adb', *a], capture_output=True, timeout=t).stdout.decode('utf8', 'replace')
def sh(c, t=90): return adb('shell', c, t=t)
def ok(b, t):
    global mal; mal += not b; s = ('OK  ' if b else 'MAL ') + t; print(s, flush=True); L.write(s + '\n'); L.flush()
def foto(n): open(f'capturas/{n}.png', 'wb').write(sp.run(['adb', 'exec-out', 'screencap', '-p'], capture_output=True).stdout)
U = None
def nodos():
    global U
    import uiautomator2                      # lee la pantalla aunque el reloj de la canción se mueva
    for _ in range(4):
        try:
            U = U or uiautomator2.connect(); U.settings['wait_timeout'] = 1
            return list(ET.fromstring(U.dump_hierarchy().encode()).iter('node'))
        except Exception as e: print('pantalla:', e); U = None; time.sleep(2)
    return []
def halla(t):
    t = t.lower(); ns = [(n, (n.get('text', '') + '|' + n.get('content-desc', '')).lower()) for n in nodos()]
    ns = [n for n, x in ns if t in x.split('|')] or [n for n, x in ns if t in x and len(t) > 2]
    if ns: return list(map(int, re.findall(r'\d+', ns[-1 if t == 'más opciones' else 0].get('bounds'))))
AGREGAR = ('📁 Mis archivos XML', 'Mis archivos XML', '🎵 Carpetas de canciones', '📥 Importar', '📂 Abrir guardada', '🎵 Otro audio', '🔎 Buscar música en MuseScore'); LISTA = AGREGAR + ('Aprender paso a paso', 'Solo acordes', 'Para practicar', 'Escoger instrumentos')
def exacto(t): return next((list(map(int, re.findall(r'\d+', n.get('bounds')))) for n in nodos() if t in (n.get('text'), n.get('content-desc'))), None)
MENU = ('Aprender paso a paso', 'Solo acordes', 'Ritmo del rasgueo', 'Solo las notas', 'Cejilla', 'Poner la letra', 'Más lento')
def toca(t, baja=0):
    for _ in range(baja + 1):
        b = halla(t)
        for puerta in ('Menú de la canción', 'Tocar', 'Agregar una canción'):      # los botones que guardan a otros
            if b or not (t in MENU if puerta == 'Menú de la canción' else t in LISTA): continue
            if puerta == 'Agregar una canción' and t not in AGREGAR: continue
            m = exacto('➕ ' + puerta if puerta[0] == 'A' else puerta)
            if m and (puerta != 'Tocar' or exacto('Mi progreso')): sh(f'input tap {(m[0]+m[2])//2} {(m[1]+m[3])//2}'); time.sleep(1.5); b = halla(t)
        if b and b[3] - b[1] > 40: sh(f'input tap {(b[0]+b[2])//2} {(b[1]+b[3])//2}'); time.sleep(1); return True
        sh('input swipe 100 1500 100 900 400'); time.sleep(.7)
    ok(False, 'no encontré el botón: ' + t); return False
import hashlib, zipfile, io
P = 'ec.jat.tablaturas'; logs = lambda t: [l for l in adb('logcat', '-d', '-s', 'TABJAT').splitlines() if t in l]
def espera(f, seg):
    t = time.time()
    while time.time() - t < seg:
        if f(): return True
        time.sleep(3)
    return False
arriba = lambda: [sh('input swipe 540 700 540 1900 200') for _ in range(5)]
for _ in range(40):
    if 'listo' in sh('touch /sdcard/Download/x && rm /sdcard/Download/x && echo listo'): break
    time.sleep(2)
sh('settings put global hide_error_dialogs 1')
def fin(e, t, v): foto('falla'); open('capturas/log.txt', 'w').write(''.join(__import__('traceback').format_exception(e, t, v)) + adb('logcat', '-d', '-s', 'TABJAT', 'AndroidRuntime')[-9000:])
sys.excepthook = fin
G = '/sdcard/Download/ReproductorJAT/Guitarras'; K = 'abcd1234'; time.sleep(8); sh(f'mkdir -p {G}'); adb('push', 'pruebas/guitarra.m4a', f'{G}/Guitarra {K} - Arpegios.m4a')
for _ in range(12):
    sh('content call --uri content://media --method scan_volume --arg external_primary'); time.sleep(4)
    if 'Arpegios' in sh('content query --uri content://media/external/audio/media --projection _display_name'): break
print(adb('install', '-r', 'prueba.apk', t=200)); sh(f'pm grant {P} android.permission.READ_MEDIA_AUDIO')
abre = lambda *x: sh(f'am start -W -n {P}/.MainActivity ' + ' '.join(x))
T = lambda q: any(q in n.get('text', '') for n in nodos())
# llega desde el Separador: hace la tablatura y abre la lección
abre('--es clave', K); ok(espera(lambda: halla('Cómo se lee'), 240), 'desde el Separador: hace la tablatura y abre la explicación'); foto('1_leer')
for i in range(4): foto(f'2_leer{i+1}'); toca('Entendí', 0)
def brazo(c, t):      # toca la cuerda c (1..6) y el traste t en el brazo
    b = halla('Brazo para responder'); d = sh('wm density'); d = int(re.findall(r'\d+', d)[-1]) / 160; iz = b[0] + 62 * d; ca = (b[2] - b[0] - 68 * d) / 5; f = (b[3] - b[1] - 30 * d) / 6
    sh(f'input tap {int(iz + (t - .5) * ca) if t else int(b[0] + 40 * d)} {int(b[1] + (c - .5) * f)}'); time.sleep(1)
ok(T('Pregunta 1'), 'llega a la práctica'); brazo(5, 3); ok(T('Ahí es la cuerda 5'), 'si se equivoca de cuerda, le explica'); foto('3_practica_mal'); brazo(2, 1); ok(T('dice 3'), 'si se equivoca de traste, le explica'); brazo(2, 3); ok(T('Eso es'), 'acierta'); foto('4_practica_bien')
toca('Siguiente ▶'); brazo(1, 0); ok(T('Eso es'), 'al aire'); toca('Siguiente ▶'); brazo(3, 2); ok(T('Eso es'), 'tercera'); toca('Siguiente ▶'); ok(T('Ya sabes leerla'), 'termina la práctica'); toca('Empezar la canción')
ok(T('Pedazo 1 de') and T('Nota 1 de'), 'abre el primer pedazo'); foto('5_nota'); tx = lambda q: next((n.get('text') for n in nodos() if q in n.get('text', '')), ''); a = tx('Nota 1 de'); print(a); ok('Cuerda' in a and ('dedo' in a or 'al aire' in a), 'dice cuerda, traste y dedo')
toca('Oír la nota'); toca('Siguiente ▶'); ok(T('Nota 2 de'), 'pasa a la nota 2'); foto('6_nota2'); toca('Anterior'); ok(T('Nota 1 de'), 'vuelve a la nota 1')
toca('Que me dicte'); time.sleep(6); print('voz:', logs('DICTA')); v_ = bool(logs('DICTA')); ok(not v_ or espera(lambda: logs('DICTA nota 2'), 40), 'dicta y avanza solo' if v_ else 'este Android simulado no tiene voz en español: no se pudo probar el dictado');
if T('Nota 2 de') or v_: toca('Que me dicte')
toca("Oír la nota")
for _ in range(7):
    if T('Ahora todo junto'): break
    toca('Siguiente ▶')
ok(T('Ahora todo junto'), 'junta el pedazo'); toca('🐢 Lento'); time.sleep(6); foto('7_junto'); toca('🏃 Normal'); time.sleep(2); toca('Oír la guitarra de la canción', 1); time.sleep(1); foto('8_original'); toca('Ya me sale'); ok(T('Pedazo 2 de') and T('Ya sabes'), 'pasa al pedazo 2')
txt = sh('cat /sdcard/Download/ReproductorJAT/Tablaturas/*.txt'); ok('Pedazos aprendidos: 1\n' in txt.replace('\r', ''), 'el avance queda con respaldo en Descargas')
def pasa():
    for _ in range(9):
        if T('Ahora todo junto') or T('Este ya te lo sabes'): break
        toca('Siguiente ▶')
    toca('Siguiente pedazo') if T('Este ya te lo sabes') else toca('Ya me sale')
igual = False
for i in range(14):
    if T('Este ya te lo sabes'):
        if not igual: foto('9_repetido')
        igual = True
    if T('Llegaste') or T('Te sabes la'): break
    if i == 1: [toca('Siguiente ▶') for _ in range(4) if not T('Ahora todo junto')]; ok(bool(halla('Juntarlo con el pedazo anterior') or toca('Juntarlo con el pedazo anterior', 2)), 'junta con el anterior'); toca('Juntarlo con el pedazo anterior', 2); time.sleep(4); arriba(); foto('10_dos_pedazos')
    pasa()
print('repetidos:', igual); a = tx('Pedazo '); sh('input keyevent 4'); time.sleep(1); ok(bool(halla('Menú de la canción')), 'atrás vuelve a la tablatura'); foto('11_tablatura')
toca('Aprender paso a paso'); b = tx('Pedazo '); print(a, '→', b); ok(b != 'Pedazo 1 de' and 'Pedazo 1 ' not in b, 'sigue donde quedó'); sh('input keyevent 4'); time.sleep(1); toca('Solo las notas'); time.sleep(3); foto('12_sonando'); sh('input keyevent 4'); time.sleep(1); ok(T('Guitarras separadas'), 'vuelve a la lista'); toca('Aprender paso a paso', 3); ok(T('Pedazo '), 'se abre desde la lista')
# notas correctas dentro de la app
import json; V = json.load(open('pruebas/guitarra.json')); A = [40, 45, 50, 55, 59, 64]; N = []; L_ = txt.replace('\r', '').split('\n')
for i, l in enumerate(L_):
    if l.startswith('@ '):
        rs = L_[i-6:i]; ts = list(map(float, l[2:].split())); cs = sorted({m.start() for r in rs for m in re.finditer(r'(?<!\d)\d+', r[2:])})
        for t, c in zip(ts, cs):
            for r, x in enumerate(rs):
                m = re.match(r'\d+', x[2:][c:])
                if m: N.append((t, A[5 - r] + int(m.group())))
us = set(); bien = 0
for t, p in N:
    q = next((i for i, v in enumerate(V) if i not in us and abs(v[0] - t) < .1 and v[1] == p), None)
    if q is not None: us.add(q); bien += 1
ok(bien >= .85 * len(V), f'notas bien: {bien} de {len(V)}, sobran {len(N) - bien}')
# ritmo del rasgueo: una canción de acordes como la de Sting
sh('input keyevent 4'); time.sleep(1)
R = lambda s, a, b: s + '|' + ''.join((a if i % 2 else b) + '----' for i in range(6))
filas = '\n'.join([R('e', '2', '2'), R('B', '2', '2'), R('G', '2', '2'), R('D', '4', '2'), R('A', '4', '-'), R('E', '2', '-')])
tab = 'Sting__Prueba_1796699293318\nHecha por Tablaturas JAT\nCálculo v2 (tiempos corregidos)\n\n' + '\n\n'.join(f'{k*42//600}:{k*42//10%60:02d}\n{filas}\n@ ' + ' '.join(f'{k*4.2+i*.7:.2f}' for i in range(6)) for k in range(4)) + '\n'
sh(f"am start -W -n {P}/.MainActivity -a android.intent.action.SEND -t text/plain --es android.intent.extra.TEXT '{tab}'"); time.sleep(3)
ok(T('Sting - Prueba'), 'abre la canción con el título limpio'); foto('13_flechas_grabacion'); toca('Ritmo del rasgueo'); ok(T('El de esta canción') and T('Llenar los silencios'), 'abre el ritmo del rasgueo, con el de la canción'); foto('14_ritmo'); toca('El más usado en baladas', 6)
toca('🐢 Lento'); vistos = set(); t0 = time.time()
while time.time() - t0 < 25 and len(vistos) < 2: vistos |= {q for q in ('La mano baja', 'La mano sube') if T(q)}
ok(len(vistos) == 2, 'dice cuándo baja y cuándo sube'); foto('15_practica'); toca('Con mute', 4); time.sleep(2); foto('16_mute'); toca('⏹ Parar')
toca('Usar este ritmo'); time.sleep(1); ok(bool(halla('Menú de la canción')) and T('mute'), 'vuelve a la canción con el ritmo'); foto('17_cancion_mute'); toca('Solo las notas'); time.sleep(4); foto('18_cancion_sonando'); toca('Tocar o pausar la canción')
toca('Ritmo del rasgueo'); ok(T('Dejarla como la grabación'), 'recuerda el ritmo elegido'); r_ = sh('grep -h Rasgueo /sdcard/Download/ReproductorJAT/Tablaturas/*.txt'); ok('a-xsa-xs' in r_, 'el ritmo queda con respaldo en Descargas'); toca('Dejarla como la grabación'); time.sleep(1); ok(bool(halla('Menú de la canción')), 'vuelve a como la grabación')
# donde la guitarra calla, rasguea
sh('input keyevent 4'); time.sleep(1); Cs = ['x02210', '320003', 'xx3211', '022100']
def grupo(k): return [''.join('-' if q == 'x' else q for q in Cs[k // 2 % 4])[::-1]] * 4
tab = 'Con huecos\nHecha por Tablaturas JAT\nCálculo v2 (tiempos corregidos)\n\n' + '\n\n'.join(f'0:{int(k*5):02d}\n' + '\n'.join(n + '|' + ''.join(c[r] + '----' for c in grupo(k)) for r, n in enumerate('eBGDAE')) + '\n@ ' + ' '.join(f'{k*5+i*.6:.2f}' for i in range(4)) for k in range(6)) + '\n'
sh(f"am start -W -n {P}/.MainActivity -a android.intent.action.SEND -t text/plain --es android.intent.extra.TEXT '{tab}'"); time.sleep(3); ok(T('Con huecos'), 'abre la canción con silencios'); foto('18b_huecos'); toca('Ritmo del rasgueo'); toca('Llenar los silencios: NO', 2); ok(bool(halla('Llenar los silencios: SÍ')), 'se prende'); foto('18c_llenar')
toca('Bajos con el pulgar: NO', 2); ok(bool(halla('Bajos con el pulgar: SÍ')), 'bajos con el pulgar'); time.sleep(2); foto('18cc_pulgar'); ok(T('Qué cuerda toca el pulgar') or bool(toca('Qué cuerda toca el pulgar', 2)), 'dice qué cuerda toca el pulgar'); foto('18cd_cuerdas'); ok(T('La menor:  5ª al aire'), 'La menor: 5ª al aire'); arriba(); toca('Bajos con el pulgar: SÍ'); toca('Rumba flamenca', 6); time.sleep(3); foto('18d_rumba'); ok(bool(halla('Rumba flamenca')), 'suena la rumba'); toca('⏹ Parar'); sh('input keyevent 4'); time.sleep(2); l_ = logs('SILENCIOS'); print(l_[-1:]); ok(bool(l_) and int(l_[-1].split()[-2]) >= 8, 'rellena los silencios: ' + ' '.join(l_[-1:])[-25:]); toca('Solo las notas'); time.sleep(4); foto('18e_llena'); toca('Tocar o pausar la canción')
r_ = sh('ls /sdcard/Download/ReproductorJAT/Tablaturas/'); ok('Mis rasgueos' in r_, 'la base de rasgueos queda con respaldo')
# 🎵 solo acordes, con la misma canción
A_ = lambda n=60: adb('logcat', '-d', '-s', 'TABJAT').split('ACORDES')[-1]
sh('input keyevent 4'); time.sleep(1); F = dict(Bb='113331', Gm='333553', Eb='668886', F='112331'); L4 = ['Bb', 'Gm', 'Eb', 'F'] * 2      # de la 1ª a la 6ª cuerda
F['Bb'] = '13331-'; F['Eb'] = '68886-'
tab = 'Cuatro acordes\nHecha por Tablaturas JAT\nCálculo v2 (tiempos corregidos)\n\n' + '\n\n'.join(f'0:{int(k*2.8):02d}\n' + '\n'.join(n + '|' + (F[c][r] + '----') * 4 for r, n in enumerate('eBGDAE')) + '\n@ ' + ' '.join(f'{k*2.8+i*.7:.2f}' for i in range(4)) for k, c in enumerate(L4)) + '\n'
sh(f"am start -W -n {P}/.MainActivity -a android.intent.action.SEND -t text/plain --es android.intent.extra.TEXT '{tab}'"); time.sleep(3); ok(T('Cuatro acordes'), 'abre la canción de cuatro acordes')
toca('Solo acordes'); ok(T('Un acorde son varias cuerdas'), 'acordes: explica qué es'); foto('20_que_es'); toca('Entendí'); foto('21_como_se_lee'); toca('Ver los acordes'); print(A_()[:200]); ok('[Bb, Gm, Eb, F] capo 3' in A_(), 'encuentra los 4 acordes y el capo')
if T('Tienes un capo'): foto('22_capo'); toca('Sí, tengo'); ok(T('Pon el capo en el traste'), 'recuerda el capo')
ok(T('Aprende cada acorde') and T('Practica los cambios'), 'los tres pasos'); foto('23_plan'); toca('Empezar ▶'); ok(T('Acorde 1 de'), 'primer acorde'); foto('24_acorde'); toca('Cuerda por cuerda'); time.sleep(1); foto('25_una_por_una'); toca('Que me dicte el acorde'); time.sleep(2)
for i in range(9):
    if T('Cambio 1 de'): break
    toca('Ya me sale')
ok(T('Cambio 1 de'), 'de los acordes pasa a los cambios'); toca('🏃 Normal'); vistos = set(); t0 = time.time()
while time.time() - t0 < 24 and len(vistos) < 2: vistos |= {q for q in ('en 1:', 'en 2:', 'en 3:', 'en 4:') if T(q)}
ok(len(vistos) >= 2, 'cuenta cuánto falta para cambiar'); foto('26_cambio')
for i in range(9):
    if T('Con la canción') and T('▶ Empezar'): break
    toca('Ya me sale')
foto('27_cancion'); toca('🏃 Normal'); toca('▶ Empezar'); time.sleep(9); foto('28_cancion_sonando')
for i in range(20):
    if T('La acompañaste'): break
    time.sleep(2)
ok(T('La acompañaste'), 'acompaña hasta el final'); foto('29_fin'); g_ = re.findall(r'AHORA (\S+) (-?[\d.]+)', A_()); print(g_); ok(len(g_) >= 8, f'avisó {len(g_)} acordes a su tiempo')
r_ = sh('grep -h "Acordes aprendidos" /sdcard/Download/ReproductorJAT/Tablaturas/*.txt'); ok('cambios' in r_ and '-' in r_, 'el avance de acordes queda con respaldo: ' + r_.strip()); sh('input keyevent 4'); sh('input keyevent 4'); time.sleep(1); ok(bool(halla('Menú de la canción')), 'atrás vuelve a la canción'); foto('30_botones')
# con la guitarra grabada de verdad, y cambiando la velocidad mientras suena
sh('input keyevent 4'); time.sleep(1); toca('Solo acordes', 4); time.sleep(2); print(A_()[:200])
if T('Tienes un capo'): toca('No tengo')
toca('Tocar con la canción'); ok(T('Suena la guitarra grabada') and not T('La banda'), 'ofrece la guitarra grabada; sin pistas no ofrece la banda'); toca('▶ Empezar'); time.sleep(12); foto('31_grabada'); toca('🐢 Lento'); time.sleep(10); toca('⏹ Parar'); ok(T('▶ Empezar'), 'se para')
V_ = [(float(l.split()[1].split(':')[2]) + 60 * float(l.split()[1].split(':')[1]), float(l.split()[-1])) for l in A_().splitlines() if 'AHORA' in l]; print(V_); ok(len(V_) >= 4, f'con la grabación avisó {len(V_)} acordes')
R_ = [round((b[1] - a[1]) / (b[0] - a[0]), 2) for a, b in zip(V_, V_[1:]) if b[1] > a[1]]; print(R_); ok(len(R_) >= 2 and abs(R_[0] - .75) < .12 and abs(R_[-1] - .5) < .12, f'va a la velocidad elegida: {R_}')
toca('🎸 Rasgueo'); toca('▶ Empezar'); time.sleep(8); foto('32_rasgueo'); ok('AHORA' in A_(), 'con rasgueo'); sh('input keyevent 4'); sh('input keyevent 4'); sh('input keyevent 4'); time.sleep(1)
import random; Z = random.Random(3); mel = [[(5, 0), (5, 1), (5, 3), (4, 0), (4, 1), (4, 3), (3, 0), (3, 2)][Z.randrange(8)] for _ in range(48)]
tab = 'Solo melodia\nHecha por Tablaturas JAT\nCálculo v2 (tiempos corregidos)\n\n' + '\n\n'.join(f'0:{k*3:02d}\n' + '\n'.join(n + '|' + ''.join((str(t) if 5 - r == c else '-') + '--' for c, t in mel[k*8:k*8+8]) for r, n in enumerate('eBGDAE')) + '\n@ ' + ' '.join(f'{k*3+i*.37:.2f}' for i in range(8)) for k in range(6)) + '\n'
sh(f"am start -W -n {P}/.MainActivity -a android.intent.action.SEND -t text/plain --es android.intent.extra.TEXT '{tab}'"); time.sleep(3); toca('Solo acordes'); ok(T('Esta guitarra puntea'), 'si es una melodía lo dice y no inventa'); foto('33_puntea'); toca('Aprenderla nota por nota'); ok(T('Pedazo 1'), 'y ofrece nota por nota')
# 👂 acordes desde el piano y el bajo: la guitarra de esta canción solo puntea
for d_, a_, n_ in ((G, 'punteo', 'Guitarra beef0001 - Punteada.m4a'), ('/sdcard/Download/JAT8D/Grabaciones separadas', 'pistas', 'Pistas 0123456789ab - Punteada.m4a')): sh(f'mkdir -p "{d_}"'); adb('push', f'pruebas/{a_}.m4a', f'{d_}/{n_}')
for _ in range(12):
    sh('content call --uri content://media --method scan_volume --arg external_primary'); time.sleep(4)
    if 'Pistas 0123' in sh('content query --uri content://media/external/audio/media --projection _display_name'): break
sh(f'am force-stop {P}'); abre('--es clave beef0001'); ok(espera(lambda: T('Pedazo 1'), 200), 'hace la tablatura de la que puntea'); sh('input keyevent 4'); time.sleep(1)
toca('Solo acordes'); ok(T('Buscando los acordes'), 'escucha las otras pistas'); toca('Seguir solo con la guitarra'); ok(T('Esta guitarra puntea'), 'sola, la guitarra no alcanza'); sh('input keyevent 4'); time.sleep(1)
toca('Solo acordes'); time.sleep(4); foto('34_escuchando'); t0 = time.time(); ok(espera(lambda: T('Aprende cada acorde') or T('Tienes un capo'), 200), f'encuentra los acordes'); print(round(time.time() - t0), 's'); foto('35_plan_oido'); print([l for l in logs('OIDO')])
x_ = re.search(r'Acordes de la canción: (.*)', sh('cat /sdcard/Download/ReproductorJAT/Tablaturas/*beef0001*') or sh('grep -h "Acordes de la" /sdcard/Download/ReproductorJAT/Tablaturas/*.txt')); x_ = x_ or re.search(r'Acordes de la canción: (.*)', sh('grep -h "Acordes de la" /sdcard/Download/ReproductorJAT/Tablaturas/*.txt'))
W_ = [q.split() for q in x_.group(1).split('; ')[2:]] if x_ else []; V2 = json.load(open('pruebas/pistas.json')); b_ = 0; n_ = 0; t = .5
while W_ and t < V2[-1][0] + .6: b_ += [c for u, c in V2 if u <= t][-1] == ([c for u, c in W_ if float(u) <= t] or ['?'])[-1]; n_ += 1; t += .05
print(logs('CANTO')); ok(bool(logs('CANTO')), 'busca en la voz cuándo se canta'); ok(n_ and b_ / n_ > .9, f'acordes bien {100*b_/max(1, n_):.0f} % del tiempo, y con respaldo')
ok({w[1] for w in W_[:-1]} == {'C', 'Am', 'Dm', 'G'}, 'los cuatro acordes y ninguno de más')
sh('input keyevent 4'); time.sleep(1); toca('Solo acordes'); time.sleep(1); ok(T('Aprende cada acorde'), 'la segunda vez abre al instante'); toca('Tocar con la canción'); toca('▶ Empezar'); time.sleep(9); foto('36_con_punteo'); ok('AHORA' in A_(), 'avisa los acordes con la guitarra que puntea')
toca('🎤 La banda'); ok(T('el guitarrista eres tú'), 'explica qué es la banda'); espera(lambda: logs('BANDA'), 60); time.sleep(14); foto('37_banda'); l_ = logs('BANDA'); print(l_)
ok(len(l_) == 1 and abs(float(l_[0].split()[-1]) - .1135) < .004, 'la banda suena sin la guitarra (con ella el nivel sería .1274)')
def ritmo(x): return [(float(l.split()[1].split(':')[2]) + 60 * float(l.split()[1].split(':')[1]), float(l.split()[-1])) for l in x.splitlines() if 'AHORA' in l]
B_ = ritmo(A_().split('BANDA')[-1]); print(B_); C_ = [round((b[1] - a[1]) / (b[0] - a[0]), 2) for a, b in zip(B_, B_[1:]) if b[0] > a[0]]; ok(len(C_) >= 2 and all(abs(c - .75) < .12 for c in C_), f'los acordes van con la banda, a la velocidad elegida: {C_}')
toca('🏃 Normal'); time.sleep(3)
for q in ('🎧 Guitarra', '🎤 La banda', '🎸 Rasgueo', '🎤 La banda'): toca(q)
time.sleep(6); ok(T('⏹ Parar') and len(logs('BANDA')) == 1, 'cambiar de música sin parar; la banda no se prepara dos veces')
ok(espera(lambda: T('La acompañaste'), 70), 'llega al final con la banda'); toca('Volver a la lista'); sh(f'am force-stop {P}'); abre('--es clave beef0001'); time.sleep(3); sh('input keyevent 4'); time.sleep(1); toca('Solo acordes'); toca('Tocar con la canción'); ok(T('el guitarrista eres tú'), 'recuerda que elegiste la banda'); toca('▶ Empezar'); time.sleep(7); ok('AHORA' in A_() , 'vuelve a sonar sin preparar'); sh('input keyevent 4'); sh('input keyevent 4')
# 🎵 carpetas de canciones, por artista y por canción (también en la pantalla más pequeña)
sh(f'am force-stop {P}'); sh('input keyevent 3'); sh('wm size 720x1280; wm density 360'); time.sleep(10); abre(); time.sleep(6)      # cambiar la densidad reinicia la pantalla: primero que se acomode
toca('🎵 Carpetas de canciones', 1); ok(espera(lambda: bool(re.search(r'2\d\d canciones en \d+ carpetas', ' '.join(n.get('text', '') for n in nodos()))), 40), 'abre las carpetas de canciones'); foto('38_carpetas')
b = halla('Por canción'); ok(b and b[2] <= 720 and b[3] - b[1] >= 90, 'los botones caben en un teléfono pequeño'); b = next((list(map(int, re.findall(r'\d+', n.get('bounds')))) for n in nodos() if n.get('text', '').startswith('📁 ABBA')), None); ok(bool(b), 'la primera carpeta es ABBA')
if b: sh(f'input tap {(b[0]+b[2])//2} {(b[1]+b[3])//2}'); time.sleep(1); ok(T('Chiquitita'), 'la carpeta se abre con sus canciones'); foto('39_abba')
toca('Por canción'); ok(T('📁 A '), 'por canción: una carpeta por letra'); foto('40_letras'); b = next((list(map(int, re.findall(r'\d+', n.get('bounds')))) for n in nodos() if 'EditText' in n.get('class', '')), None)
if b: sh(f'input tap {(b[0]+b[2])//2} {(b[1]+b[3])//2}'); time.sleep(1); sh('input text perales%samerica'); time.sleep(2); ok(T('1 canción') and T('América'), 'el buscador encuentra sin tildes'); foto('41_buscar')
if b: sh('input keyevent 4'); time.sleep(1); toca('América'); ok(T('MuseScore') and T('GProTab') and T('BitMidi'), 'muestra MuseScore y las páginas gratis'); foto('41_paginas'); toca('Cerrar'); b = halla('← Volver')
sh('input keyevent 4'); time.sleep(2); ok(T('Agregar una canción'), 'atrás vuelve al inicio'); sh(f'am force-stop {P}'); sh('wm size reset; wm density reset'); abre(); time.sleep(2)
exec(open('pruebas/probar_practica.py').read())      # 🪜 la escalera, el afinador, la pausa y el menú
exec(open('pruebas/probar_importar.py').read())      # 📥 abrir .mxl por todas las puertas
sh(f'monkey -p {P} --throttle 40 --pct-syskeys 0 --pct-appswitch 0 -s 5 1000', t=200); lg = adb('logcat', '-d', '-s', 'AndroidRuntime', 'TABJAT'); ok('FATAL' not in lg, '1000 toques al azar: no se cierra'); open('capturas/log.txt', 'w').write(lg[-9000:]); sys.exit(1 if mal else 0)
