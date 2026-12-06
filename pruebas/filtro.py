import numpy as np, json, ref
F=np.load('frames.npy'); O=np.load('onsets.npy')
T=ref.tiempos(F.shape[0])
def notas_tab(F,O,onset_t=0.5,frame_t=0.3,min_len=8,energia=11):
    # igual que la referencia, PERO solo con ataques claros (sin el "truco melodía"), y marca la fuerza del ataque
    nT=F.shape[0]
    picos=np.zeros_like(O); pk=(O[1:-1]>O[:-2])&(O[1:-1]>=O[2:]); picos[1:-1][pk]=O[1:-1][pk]
    ti,fi=np.where(picos>=onset_t)
    orden=np.lexsort((fi,ti))[::-1]
    resto=F.copy(); ev=[]
    for k in orden:
        t0,f=ti[k],fi[k]
        if t0>=nT-1: continue
        i=t0+1;c=0
        while i<nT-1 and c<energia:
            c=c+1 if resto[i,f]<frame_t else 0; i+=1
        i-=c
        if i-t0<=min_len: continue
        resto[t0:i,f]=0
        ev.append([int(t0),int(i),int(f+21),float(F[t0:i,f].mean()),float(O[t0,f])])
    ev.sort()
    # armónicos: nota 12/19/24 más arriba que empieza casi junto (±5 cuadros) con otra más fuerte abajo
    fuera=set()
    for a,x in enumerate(ev):
        for b,y in enumerate(ev):
            if a!=b and abs(x[0]-y[0])<=5 and x[2]-y[2] in (12,19,24) and x[3]<y[3]*1.05: fuera.add(a)
    return [x for a,x in enumerate(ev) if a not in fuera]
def evaluar(det):
    v=json.load(open('verdad.json'))
    d=[(float(T[s]),m) for s,e,m,*_ in det]
    ok=sum(1 for t,m in v if any(abs(t-x)<0.08 and y==m for x,y in d))
    extra=sum(1 for x,y in d if not any(abs(t-x)<0.08 and m==y for t,m in v))
    return ok,len(v),extra
for ot in (0.5,0.4,0.3):
    for ml in (8,11):
        print('onset',ot,'min',ml, evaluar(notas_tab(F,O,onset_t=ot,min_len=ml)))

def unir(ev, fuerte=0.8, hueco=4):
    # Basic Pitch "vuelve a atacar" las notas que siguen sonando cuando entra otra: se unen a la anterior
    ev=sorted(ev); fin={}; out=[]
    for x in ev:
        s,e,m,amp,on=x
        if m in fin and s<=fin[m][1]+hueco and on<fuerte:
            fin[m][1]=max(fin[m][1],e); continue
        y=[s,e,m,amp,on]; out.append(y); fin[m]=y
    return out
if __name__=='__main__':
    for ot in (0.5,0.4):
        for fu in (0.75,0.8,0.85):
            for h in (4,15,40):
                print('onset',ot,'fuerte',fu,'hueco',h, evaluar(unir(notas_tab(F,O,onset_t=ot),fu,h)))

def final(F,O,debil=0.3,amp_min=0.5):
    fuertes=unir(notas_tab(F,O,onset_t=0.5),0.8,15)
    debiles=[x for x in unir(notas_tab(F,O,onset_t=debil),0.8,15) if x[4]<0.5 and x[3]>=amp_min]
    todo=fuertes[:]
    for x in debiles:
        if not any(y[2]==x[2] and y[0]-15<=x[0]<=y[1]+15 for y in todo): todo.append(x)
    return unir(todo,0.8,15)
if __name__=='__main__':
    for d in (0.3,0.4):
        for a in (0.4,0.5,0.6):
            print('debil',d,'amp',a,evaluar(final(F,O,d,a)))
