import json
ref=json.load(open('ref_gp.json')); kt=json.load(open('kt_gp.json'))
STD=[64,59,55,50,45,40]
ok=0; tot=0
for f in sorted(ref):
    r=ref[f]; k=kt.get(f)
    if 'error' in k: print('ERROR',f,k['error']); continue
    ts=r['tempos']
    def seg(q):
        s=0; qa=0; bpm=max(20,min(400,ts[0][1]))
        for qq,tt in ts:
            if qq>q: break
            s+=(qq-qa)*60/bpm; qa=qq; bpm=max(20,min(400,tt))
        return s+(q-qa)*60/bpm
    rp=[p for p in r['pistas'] if not p['bateria'] and p['notas']]
    if len(rp)!=len(k['pistas']): print('PISTAS',f,len(rp),len(k['pistas']))
    for a,b in zip(rp,k['pistas']):
        tot+=1
        if a['tuning']==STD:
            ra=sorted((round(seg(q),2),6-s,fr) for q,s,fr in a['notas'] if 0<=fr<=30)
            kb=sorted((round(t,2),c,fr) for t,c,fr in b['notas'])
            # dedupe same time/string
            ra=sorted(set(ra)); kb=sorted(set(kb))
            if ra==kb: ok+=1
            else:
                sa=set(ra); sk=set(kb)
                print('DIF',f,a['nombre'],len(ra),len(kb),'faltan',sorted(sa-sk)[:4],'sobran',sorted(sk-sa)[:4])
        else:
            n1=len(a['notas']); n2=len(b['notas'])
            if abs(n1-n2)<=max(2,n1*0.2): ok+=1
            else: print('NOEST',f,a['nombre'],a['tuning'],n1,n2)
print('ok',ok,'de',tot)
