"""Abre una partitura de piano comprimida (.mxl, como las de MuseScore) por todas las puertas: 📥, 📂, «Abrir con» y «Compartir»."""
if 'halla' not in globals():
    exec(open('pruebas/probar_app.py').read().split("G = '/sdcard")[0]); time.sleep(8)
    T = lambda q: any(q in n.get('text', '') for n in nodos())
    print(adb('install', '-r', 'prueba.apk', t=200)); sh(f'pm grant {P} android.permission.READ_MEDIA_AUDIO')
    sys.excepthook = sys.__excepthook__
M_ = 'piano-prueba.mxl'; adb('push', 'pruebas/importar/piano.mxl', f'/sdcard/Download/{M_}')
for _ in range(10):
    sh('content call --uri content://media --method scan_volume --arg external_primary'); time.sleep(3)
    q_ = sh("content query --uri content://media/external/file --projection _id:_display_name:mime_type"); f_ = re.search(r'_id=(\d+), _display_name=' + M_ + r', mime_type=(\S+)', q_)
    if f_: break
print('tipo que le pone Android al .mxl:', f_ and f_.group(2)); u_ = 'content://media/external/file/' + f_.group(1)
def lista(): sh(f'am force-stop {P}'); sh(f'am start -W -n {P}/.MainActivity'); time.sleep(2)
def llego(q, n):
    b = espera(lambda: T('¿Cómo la arreglo'), 25); foto(n); ok(b, q)
def elige(q, n):
    lista(); toca(q); time.sleep(4); foto(n + '_elegir')
    if not halla(M_): toca('Show roots'); time.sleep(2); toca('Downloads'); time.sleep(3)
    foto(n + '_carpeta')
    if halla(M_): toca(M_)
elige('📥 Importar', '40_importar'); llego('📥 Importar abre el .mxl', '41_importar')
if T('¿Cómo la arreglo'): toca('Completo'); ok(espera(lambda: T('Lista para guitarra'), 40), 'lo arregla para guitarra'); foto('42_lista'); toca('Ver'); time.sleep(2); ok(bool(halla('Menú de la canción')), 'se ve la tablatura'); foto('43_tablatura')
elige('📂 Abrir guardada', '44_abrir'); llego('📂 Abrir guardada también abre el .mxl', '45_abrir')
for t_ in dict.fromkeys([f_.group(2), 'application/zip', 'application/x-zip-compressed', 'application/octet-stream', 'application/vnd.recordare.musicxml', '*/*']):
    for a_ in ('VIEW', 'SEND'):
        r_ = sh(f"cmd package query-activities --brief -a android.intent.action.{a_} -c android.intent.category.DEFAULT -t '{t_}'" + (f' -d {u_}' if a_ == 'VIEW' else '')); ok(P in r_, f'aparece en {"«Abrir con»" if a_ == "VIEW" else "«Compartir»"} con el tipo {t_}')
lista(); print(sh(f'am start -W -n {P}/.MainActivity -a android.intent.action.VIEW -d {u_} -t application/zip --grant-read-uri-permission')); llego('«Abrir con» lo abre', '46_abrir_con')
lista(); print(sh(f'am start -W -n {P}/.MainActivity -a android.intent.action.SEND -t application/zip --eu android.intent.extra.STREAM {u_} --grant-read-uri-permission')); ok(espera(lambda: T('No se pudo abrir'), 15), 'si Android no da permiso de lectura, el aviso lo explica y no se va solo'); foto('47_aviso'); toca('Entendido')
# desde el Separador: una hoja con los instrumentos elegidos → pregunta el nivel y hace una sola tablatura
adb('push', 'pruebas/importar/juntas.mxl', '/sdcard/Download/Partitura 0123456789ab - Prueba (voz y teclado y guitarra).mxl')
for _ in range(10):
    sh('content call --uri content://media --method scan_volume --arg external_primary'); time.sleep(3)
    f_ = re.search(r'_id=(\d+), _display_name=Partitura 0123', sh("content query --uri content://media/external/file --projection _id:_display_name"))
    if f_: break
sh(f'am start -W -n {P}/.MainActivity -a android.intent.action.VIEW -d content://media/external/file/{f_.group(1)} -t application/vnd.recordare.musicxml --ez unir true --grant-read-uri-permission')
ok(espera(lambda: T('Melodía: «Voz»'), 25), 'varios instrumentos: pregunta qué tan completa, con la voz de melodía'); foto('48_unir'); toca('Fácil'); ok(espera(lambda: T('Tu pista final está lista'), 40), 'los une en una sola tablatura'); foto('49_unida'); toca('Ver'); time.sleep(2); ok(T('Guitarra + Voz + Teclado (Fácil)') and bool(halla('Menú de la canción')), 'el título dice qué instrumentos lleva'); foto('50_unida_tab')
ok(T('El canto empieza en') and T('Aquí empieza el canto'), 'dice cuándo empieza el canto'); toca('El canto empieza en'); ok(T('Buscar') and T('Pegar'), 'pide la letra y explica cómo'); foto('50b_letra')
e_ = [n for n in nodos() if n.get('class', '').endswith('EditText')][0]; b = list(map(int, re.findall(r'\d+', e_.get('bounds')))); sh(f'input tap {(b[0]+b[2])//2} {(b[1]+b[3])//2}'); time.sleep(1)
for l_ in ('primera%slinea%sinventada', 'segunda%slinea%sinventada', 'tercera%slinea%sinventada'): sh(f'input text {l_}'); sh('input keyevent 66')
sh('input keyevent 4'); time.sleep(1); toca('Listo'); time.sleep(1); ok(T('«primera linea inventada»'), 'pone la letra en su lugar'); foto('50c_con_letra'); toca('Solo las notas'); vistos = set(); t0 = time.time()
while time.time() - t0 < 40 and len(vistos) < 2: vistos |= {q for q in ('entra en', 'Sigue: segunda') if T(q)}
ok(len(vistos) == 2, f'avisa la entrada y va mostrando la letra: {vistos}'); foto('50d_cantando'); toca('Tocar o pausar la canción'); ok('Letra ' in sh('grep -h "^Letra" /sdcard/Download/ReproductorJAT/Tablaturas/*.txt'), 'la letra queda con respaldo')
sh('input keyevent 4'); time.sleep(2); ok(T('Hacer mi pista final'), 'atrás vuelve a la mesa de pistas'); foto('51_mesa')
# las pistas que el Separador deja dentro de la guitarra
import struct; x_ = open('pruebas/importar/juntas.mxl', 'rb').read(); open('/tmp/gh.m4a', 'wb').write(open('pruebas/guitarra.m4a', 'rb').read() + struct.pack('>I', len(x_) + 28) + b'freeJATHOJA1' + x_ + struct.pack('>I', len(x_)) + b'JATFINH1')
sh('mkdir -p /sdcard/Download/ReproductorJAT/Guitarras'); adb('push', '/tmp/gh.m4a', '/sdcard/Download/ReproductorJAT/Guitarras/Guitarra cafe0002 - Con instrumentos.m4a')
for _ in range(10):
    sh('content call --uri content://media --method scan_volume --arg external_primary'); time.sleep(3)
    if 'cafe0002' in sh('content query --uri content://media/external/audio/media --projection _display_name'): break
lista(); toca('Escoger instrumentos', 8); ok(espera(lambda: T('Hacer mi pista final (3 pistas)'), 25), 'escoger instrumentos: abre la mesa con las 3 pistas'); foto('52_escoger')
toca('Silenciar Teclado', 3); ok(T('(2 pistas)'), 'quita el teclado'); toca('Hacer mi pista final'); time.sleep(1); toca('Fácil'); ok(espera(lambda: T('Tu pista final está lista'), 40), 'hace la tablatura con los dos que quedan'); toca('Ver'); time.sleep(2); ok(T('· Guitarra + Voz (Fácil)'), 'lleva solo voz y guitarra'); foto('53_dos')
# 📁 mis archivos XML: los encuentra sola
lista(); toca('Mis archivos XML'); ok(T('Un permiso, una sola vez'), 'sin permiso, explica para qué es'); foto('60_permiso'); toca('Dar permiso'); time.sleep(3); foto('61_interruptor')
sh(f'appops set --uid {P} MANAGE_EXTERNAL_STORAGE allow'); sh('input keyevent 4'); time.sleep(3)
if not T('encontradas'): lista(); toca('Mis archivos XML')
sh("echo '<factura/>' > /sdcard/Download/factura-9.xml"); sh("mkdir -p /sdcard/Download/Partituras"); adb('push', 'pruebas/importar/juntas.mxl', '/sdcard/Download/Partituras/Recien_bajada.mxl'); sh('touch /sdcard/Download/Partituras/Recien_bajada.mxl')
ok(espera(lambda: T('encontradas'), 20), 'encuentra las partituras'); ok(T('✔ piano-prueba'), 'marca la que ya está guardada'); lista(); toca('Mis archivos XML'); time.sleep(3); foto('62_mis_archivos')
ok(T('🎼 Recien bajada'), 'la recién descargada aparece sola, sin volver a elegir carpeta'); ok(not T('factura'), 'un .xml que no es música no sale')
toca('Recien bajada'); ok(espera(lambda: T('Hacer mi pista final'), 25), 'la abre de un toque'); foto('63_abierta'); sh('input keyevent 4'); time.sleep(3); ok(T('encontradas') and T('✔ Recien bajada'), 'atrás vuelve a la lista, y ya sale guardada'); foto('64_guardada')
toca('piano-prueba'); ok(espera(lambda: T('¿Cómo la arreglo'), 25), 'abre la de piano'); toca('Fácil'); espera(lambda: T('Lista para guitarra'), 40); toca('Ver'); time.sleep(1); ok(bool(halla('Menú de la canción')), 'se ve la tablatura'); sh('input keyevent 4'); time.sleep(3); ok(T('encontradas'), 'de la tablatura también vuelve a la lista'); sh('input keyevent 4'); time.sleep(1); ok(T('Otro audio'), 'y de ahí al inicio')
lista(); foto('65_inicio')
