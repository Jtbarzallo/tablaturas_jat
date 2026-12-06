# Arma una guitarra de prueba con notas conocidas usando las muestras reales (FreePats acero)
import numpy as np, subprocess, json
SR=22050
M='/home/claude/reproductor-de-m-sica-claude/muestras/acero/'
def leer(f):
    raw=subprocess.run(['ffmpeg','-loglevel','error','-i',f,'-f','f32le','-ac','1','-ar',str(SR),'-'],capture_output=True).stdout
    return np.frombuffer(raw,np.float32).copy()
cache={}
def nota(m):
    if m not in cache: cache[m]=leer(f'{M}{m}.ogg')
    return cache[m]
ev=[]  # (tiempo, midi)
t=0.5
# 1) melodía (escala de La menor ascendente)
for m in [57,59,60,62,64,65,67,69]: ev.append((t,m)); t+=0.35
t+=0.5
# 2) arpegios Am - C - G - E (p-i-m-a)
for acorde in [[45,52,57,60,64],[48,52,55,60,64],[43,47,50,55,59],[40,47,52,56,59]]:
    for m in acorde: ev.append((round(t,3),m)); t+=0.25
    t+=0.25
t+=0.5
# 3) acordes rasgueados (casi a la vez, 15 ms entre cuerdas)
for acorde in [[45,52,57,60,64],[41,48,53,57,60,65],[43,47,50,55,59,67]]:
    for k,m in enumerate(acorde): ev.append((round(t+0.015*k,3),m))
    t+=1.2
# 4) riff con notas agudas
for m in [76,74,72,71,69,67,69,71,72]: ev.append((round(t,3),m)); t+=0.3
dur=t+2
y=np.zeros(int(dur*SR),np.float32)
for (tt,m) in ev:
    s=nota(m)[:int(1.2*SR)]; i=int(tt*SR); y[i:i+len(s)]+=s*0.5
y/=np.abs(y).max()*1.1
subprocess.run(['ffmpeg','-y','-loglevel','error','-f','f32le','-ar',str(SR),'-ac','1','-i','-','guitarra.wav'],input=y.tobytes())
json.dump(ev,open('verdad.json','w')); print(len(ev),'notas', round(dur,1),'s')
