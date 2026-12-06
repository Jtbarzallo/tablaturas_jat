import numpy as np, json, subprocess, ref
from filtro import notas_tab, unir
ref.modelo.__defaults__=('/home/claude/reproductor-de-m-sica-claude/android/app/src/main/assets/nmp.onnx',)
SR=22050; N=ref.N; OLEN=ref.OLEN; PASO=ref.PASO; OLAP=ref.OLAP
a=ref.leer('guitarra.wav'); v=json.load(open('verdad.json')); dur=len(a)/SR
rep=13; audio=np.concatenate([a]*rep); verdad=[(t+k*dur,m) for k in range(rep) for t,m in v]
print('canción de prueba', round(len(audio)/SR/60,1),'min,', len(verdad),'notas')
import onnxruntime as ort
s=ort.InferenceSession(ref.modelo.__defaults__[0])
n0=len(audio); nT=n0//256
ventanas=[]; i=0; total=n0+OLEN//2
while i<total:
    w=np.array([audio[k] if 0<=k<n0 else 0 for k in range(i-OLEN//2,i-OLEN//2+N)],np.float32) if False else None
    ini=i-OLEN//2; w=np.zeros(N,np.float32); lo=max(0,ini); hi=min(n0,ini+N); w[lo-ini:hi-ini]=audio[lo:hi]
    r=s.run(['StatefulPartitionedCall:1','StatefulPartitionedCall:2'],{'serving_default_input_2:0':w[None,:,None]})
    ventanas.append((i,r[0][0],r[1][0])); i+=PASO
def armar(modo):
    F=np.zeros((nT,88),np.float32); O=np.zeros((nT,88),np.float32); esc=0
    for (i,f,o) in ventanas:
        for k in range(OLAP//2,172-OLAP//2):
            if modo=='antes':
                if esc>=nT: break
                F[esc]=f[k]; O[esc]=o[k]; esc+=1
            else:
                g=int(round((i-OLEN//2+k*256)/256))
                if 0<=g<nT: F[g]=f[k]; O[g]=o[k]
    return F,O
for modo in ('antes','arreglado'):
    F,O=armar(modo)
    det=[(s/ (SR/256),m) for s,e,m,*_ in unir(notas_tab(F,O),0.8,15)]
    def bien(desde,hasta):
        vv=[(t,m) for t,m in verdad if desde<=t<hasta]
        return sum(1 for t,m in vv if any(abs(t-x)<0.08 and y==m for x,y in det)), len(vv)
    ult=[x for x,y in det]
    print(f'{modo:10s}: primer minuto {bien(0,60)}, último minuto {bien(n0/SR-60,1e9)}, última nota detectada {max(ult):.1f}s de {n0/SR:.1f}s')
