"""🪜 Practicar antes de tocar, 🎯 afinador, ⏸ pausa en cada renglón, ☰ menú, letra de la partitura y cejilla."""
if 'halla' not in globals():
    exec(open('pruebas/probar_app.py').read().split("G = '/sdcard")[0]); time.sleep(8)
    T = lambda q: any(q in n.get('text', '') for n in nodos())
    print(adb('install', '-r', 'prueba.apk', t=200)); sh(f'pm grant {P} android.permission.READ_MEDIA_AUDIO')
    sys.excepthook = sys.__excepthook__
sh(f'pm revoke {P} android.permission.RECORD_AUDIO')
E_ = ['-----3---3-----', '---1---1---1---', '-0---0---2---2-', '-2---0---3-----', '-3-------------', '-----3---1-----']
tab = 'Para practicar\nHecha por Tablaturas JAT\nCálculo v2 (tiempos corregidos)\n\n'
col = sorted({m for l in E_ for m, c in enumerate(l) if c != '-'})
tab += '\n\n'.join(f'0:{int(k*4):02d}\n' + '\n'.join(n + '|' + E_[r] for r, n in enumerate('eBGDAE')) + '\n@ ' + ' '.join(f'{k*4+i*.5:.2f}' for i in range(len(col))) for k in range(9)) + '\n'
sh(f"am start -W -n {P}/.MainActivity -a android.intent.action.SEND -t text/plain --es android.intent.extra.TEXT '{tab}'"); time.sleep(3)
ok(T('Para practicar'), 'abre la canción de práctica'); foto('50_cancion'); ok(T('▶ Tocar') and T('🪜 Practicar') and not T('Velocidad'), 'arriba queda limpio: tocar, practicar y menú')
toca('Menú de la canción'); foto('51_menu'); ok(T('Nota por nota') and T('Solo acordes'), 'el menú tiene lo demás'); sh('input keyevent 4'); time.sleep(1); ok(T('Para practicar') and not T('Solo acordes'), 'atrás cierra el menú, no la canción')
# ⏸ en el renglón y en el botón grande
n0_ = len(logs('PAUSA en')); toca('▶ 0:00'); time.sleep(3); foto('52_bolita'); b = next((list(map(int, re.findall(r'\d+', n.get('bounds')))) for n in nodos() if n.get('text', '').startswith('⏸ 0:')), None); ok(bool(b), 'el renglón que suena muestra ⏸')
if b: sh(f'input tap {(b[0]+b[2])//2} {(b[1]+b[3])//2}'); time.sleep(1); foto('53_pausa'); ok(len(logs('PAUSA en')) == n0_ + 1, 'se pausa desde el renglón: ' + ''.join(logs('PAUSA en'))[-22:])
toca('Tocar o pausar la canción'); time.sleep(4); foto('53b_sigue'); x_ = logs('SIGUE desde'); y_ = logs('PAUSA en'); ok(x_ and y_ and x_[-1].split()[-1] == y_[-1].split()[-1] != 'null', 'sigue desde donde quedó'); toca('Tocar o pausar la canción'); time.sleep(1); z_ = logs('PAUSA en')[n0_:]; print(z_); ok(len(z_) == 2 and float(z_[1].split()[-1]) > float(z_[0].split()[-1]) + 1, 'avanzó, y se pausa con el botón grande')
# la escalera
toca('Practicar antes de tocar'); ok(T('Estrofa 1 de') and T('Posturas de la mano') and T('Los cambios') and T('Escala de') and T('Tocar la estrofa'), 'los cuatro peldaños'); foto('54_escalera'); l_ = logs('PRACTICA'); print(l_[-1:]); ok('Do mayor' in l_[-1] or 'La menor' in l_[-1], 'encuentra la escala')
toca('Peldaño 1'); ok(T('Postura 1 de') and T('Toca la cuerda'), 'primera postura'); foto('55_postura')
toca('Prender o apagar el micrófono'); time.sleep(2); foto('56_permiso')
for q in ('While using the app', 'Mientras la app está en uso', 'Only this time'):
    if halla(q): toca(q); break
time.sleep(2); ok(T('👂 Te escucho'), 'pide permiso y escucha'); toca('Oír la postura'); time.sleep(1); foto('57_escucha'); toca('Ver la mano'); time.sleep(1.2); foto('57b_mano'); time.sleep(4); foto('57c_mano'); sh('input keyevent 3'); time.sleep(2); abre(); time.sleep(2); ok(T('👂 Te escucho') and T('Postura 1'), 'al volver sigue escuchando')
for i in range(12):
    if T('Siguiente peldaño'): break
    toca('✔ Ya me salió')
ok(T('Te sabes las posturas'), 'termina las posturas'); foto('58_fin'); toca('Siguiente peldaño'); toca('Peldaño 2'); ok(T('Cambio 1 de'), 'los cambios'); toca('✔ Ya me salió'); time.sleep(1); ok(T('⚓ Ancla') or T('↔ Guía') or T('como un bloque'), 'dice cómo pasar de una postura a otra'); foto('58b_cambio')
toca('Prender o apagar el micrófono'); toca('Ida y vuelta', 1); toca('Empezar o pausar'); time.sleep(10); foto('58c_vaiven'); ok(T('cambios') or T('cambio'), 'ida y vuelta cuenta los cambios'); toca('Empezar o pausar'); ok(T('En pausa'), 'y se pausa'); sh('input keyevent 4'); time.sleep(1); ok(T('Cambio 2 de'), 'atrás vuelve al cambio'); toca('Prender o apagar el micrófono')
for i in range(18):
    if T('Siguiente peldaño'): break
    toca('✔ Ya me salió')
toca('Siguiente peldaño'); toca('Peldaño 3'); ok(T('Nota 1 de 8') and T('Sus notas:'), 'la escala, nota por nota'); foto('59_escala'); toca('Oír la escala'); time.sleep(3); foto('60_escala_suena'); ok(T('⏸ Pausa'), 'la escala suena y se puede pausar'); toca('Oír la escala'); ok(T('▶ Óyela'), 'pausa la escala')
sh('input swipe 500 1300 500 700 300'); time.sleep(1); toca('Más rápido'); ok(T('Velocidad 60 %'), 'sube la velocidad'); toca('Más lento'); toca('Más lento'); ok(T('Velocidad 40 %'), 'baja la velocidad'); arriba(); toca('Intercalar con rasgueo', 2); ok(T('1 de 20'), 'intercalado: escala y rasgueo')
for _ in range(4): toca('✔ Ya me salió')
ok(T('rasga este acorde'), 'a las cuatro notas toca rasgar'); foto('60b_intercalado'); toca('◀ Escala'); ok(T('Nota 1 de 8'), 'vuelve a la escala'); toca('✔ Ya me sale')
toca('Peldaño 4', 1); ok(T('1 de ') and T('Al ritmo'), 'la estrofa espera en la primera nota'); foto('61_estrofa'); time.sleep(3); ok(T(': cuerda') , 'no avanza sola'); toca('✔ Ya me salió'); ok(any(n.get('text', '').startswith(('👂 2 de', '👉 2 de')) for n in nodos()), 'pasa a la nota 2')
toca('🏃 Al ritmo'); sh('input keyevent 3'); time.sleep(2); abre(); time.sleep(2); ok(T('👂 Te escucho') and T('▶ Tocar'), 'al ritmo: vuelve del fondo escuchando'); ok(T('Velocidad 40 %') or toca('Más lento', 1) is not None, 'al ritmo, a la velocidad elegida'); toca('Tocar o pausar'); time.sleep(8); foto('62_ritmo'); ok(T('⏸ Pausa'), 'la bolita marca el paso'); toca('Tocar o pausar'); ok(T('▶ Seguir'), 'al ritmo también se pausa'); toca('Tocar o pausar')
r_ = espera(lambda: T('de cada 100 a tiempo') or T('Te salió bien'), 110); foto('63_resultado'); ok(r_, 'al final da el resultado'); l_ = logs('RITMO'); print(l_); ok(not l_ or 'velocidad 30' in l_[-1], 'si no suena nada, baja la velocidad'); sh('input swipe 500 1300 500 500 300'); time.sleep(1); ok(bool(halla('Oír mi grabación')), 'queda la grabación para oírse'); foto('64_grabacion')
if halla('Oír mi grabación'): toca('Oír mi grabación'); ok(T('⏹ Parar'), 'se oye la grabación'); toca('🎧 La original'); time.sleep(1); ok(T('⏹ Parar'), 'se oye la original')
sh('input keyevent 4'); time.sleep(1); ok(T('Estrofa 1 de') and T('🔥 1 día'), 'atrás vuelve a la escalera, y cuenta el día'); foto('65_escalera_avance')
r_ = sh('grep -h "Escalera de" /sdcard/Download/ReproductorJAT/Tablaturas/*.txt; ls /sdcard/Download/ReproductorJAT/Tablaturas/'); print(r_[:300]); ok('posturas' in r_ and 'Mi práctica' in r_ and 'Mi grabación' in r_, 'avance, días y grabación con respaldo en Descargas')
toca('🎯 Afinar'); ok(T('Afinador') and T('Toca una cuerda'), 'el afinador'); foto('66_afinador'); toca('Cuerda 5'); time.sleep(1); foto('67_afinador5'); toca('◀ Volver'); ok(T('Estrofa 1 de'), 'del afinador vuelve a la escalera'); sh('input keyevent 4'); time.sleep(1); ok(T('▶ Tocar'), 'y de la escalera a la canción')
toca('Cejilla'); time.sleep(1); ok(T('CLOSE') or T('Cerrar') or T('CERRAR'), 'la cejilla explica'); foto('68_cejilla'); sh('input keyevent 4'); time.sleep(1)
# 🧭 ruta y 📈 progreso
sh('input keyevent 4'); time.sleep(1); sh('input keyevent 4'); time.sleep(1.5); ok(all(T(q) for q in ('Aprender', 'Practicar', 'Tocar', 'Mi progreso')), 'inicio: cuatro botones grandes'); foto('68a_inicio'); toca('Menú principal'); ok(T('Afinador') and T('Actualizar'), 'lo demás está en el menú'); foto('68a_menu'); sh('input keyevent 4'); time.sleep(1); toca('Aprender'); ok(espera(lambda: T('De la más fácil'), 40), 'la ruta ordena las canciones'); foto('68b_ruta'); print(logs('RUTA')[-1:]); ok(T('Fácil') or T('Intermedio'), 'dice el nivel'); ok(T('Para practicar') or bool(halla('Seguir la ruta')), 'dice cuál sigue'); sh('input keyevent 4'); time.sleep(1)
toca('Mi progreso'); ok(espera(lambda: T('Últimos 14 días'), 40) and T('Ya dominas'), 'el progreso'); foto('68c_progreso'); sh('input keyevent 4'); time.sleep(1); toca('Practicar'); ok(espera(lambda: T('Estrofa 1 de'), 15), 'Practicar abre la última canción en su escalera'); sh('input keyevent 4'); time.sleep(1); ok(T('▶ Tocar'), 'y atrás queda la canción')
# teléfono pequeño
sh('input keyevent 3'); sh('wm size 720x1280; wm density 320'); time.sleep(8); abre(); time.sleep(4)
if exacto('Mi progreso'): foto('69_chico_inicio'); toca('Practicar')
else: toca('Practicar antes de tocar')
ok(espera(lambda: T('Estrofa 1 de'), 20), 'teléfono pequeño: abre la escalera'); foto('70_chico_escalera'); toca('Peldaño 1'); time.sleep(1); foto('71_chico_postura'); toca('Ver la mano'); time.sleep(2); foto('71b_chico_mano'); b = halla('✔ Ya me salió'); ok(bool(b) and b[2] <= 720 and b[3] <= 1280, 'en un teléfono pequeño caben los botones'); sh('input keyevent 4'); toca('Peldaño 4', 2); time.sleep(1); foto('72_chico_estrofa'); b = halla('✔ Ya me salió'); ok(bool(b) and b[3] <= 1280, 'en la estrofa también caben'); ok(any(': cuerda' in n.get('text', '') and int(re.findall(r'\d+', n.get('bounds'))[3]) < 900 for n in nodos()), 'y el aviso verde o rojo queda a la vista'); sh('input keyevent 4'); sh('input keyevent 4'); time.sleep(1); foto('72a_chico_cancion'); sh(f'am force-stop {P}'); abre(); time.sleep(3); foto('72b_chico_inicio')
sh(f'am force-stop {P}'); sh('wm size reset; wm density reset'); time.sleep(8); abre(); time.sleep(3); ok(exacto('Mi progreso') is not None, 'abre en el inicio'); foto('73_inicio')
