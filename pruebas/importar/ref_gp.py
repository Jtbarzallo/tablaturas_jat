import guitarpro, json, sys, glob, os
out={}
for f in sorted(glob.glob('/tmp/pgp/tests/*.gp[345]')):
    try:
        s=guitarpro.parse(f)
    except Exception as e:
        out[os.path.basename(f)]={'error':str(e)}; continue
    # tempo map (quarters)
    tempos=[(0.0,s.tempo)]
    pistas=[]
    for ti,t in enumerate(s.tracks):
        notas=[]
        for m in t.measures:
            for v in m.voices:
                for b in v.beats:
                    q=(b.start-960)/960.0
                    mt=b.effect.mixTableChange
                    if mt is not None and mt.tempo is not None and mt.tempo.value>0 and ti==0:
                        pass
                    for n in b.notes:
                        if n.type in (guitarpro.NoteType.tie, guitarpro.NoteType.dead): continue
                        notas.append((q,n.string,n.value))
        tuning=[st.value for st in t.strings]
        pistas.append({'nombre':t.name,'bateria':t.isPercussionTrack,'cuerdas':len(t.strings),'tuning':tuning,'notas':notas})
    # tempo changes from any track
    for t in s.tracks:
        for m in t.measures:
            for v in m.voices:
                for b in v.beats:
                    mt=b.effect.mixTableChange
                    if mt is not None and mt.tempo is not None and mt.tempo.value>0:
                        tempos.append(((b.start-960)/960.0, mt.tempo.value))
    out[os.path.basename(f)]={'tempo':s.tempo,'tempos':sorted(tempos),'pistas':pistas}
json.dump(out,open('ref_gp.json','w'))
print(len(out), sum(1 for v in out.values() if 'error' in v))
