import json, mido
r=json.load(open('ref_gp.json'))
p=[x for x in r['Demo v5.gp5']['pistas'] if x['notas'] and x['tuning']==[64,59,55,50,45,40]][0]
notas=sorted(p['notas'])[:200]
STD=[64,59,55,50,45,40]
# MIDI: tempo 100 then 140 at quarter 8
tpq=480
mid=mido.MidiFile(ticks_per_beat=tpq); tr=mido.MidiTrack(); mid.tracks.append(tr)
tr.append(mido.MetaMessage('track_name',name='Guitarra',time=0))
tr.append(mido.Message('program_change',program=25,channel=0,time=0))
ev=[(0,'tempo',mido.bpm2tempo(100)),(8*tpq,'tempo',mido.bpm2tempo(140))]
for q,s,f in notas:
    m=STD[s-1]+f
    ev.append((int(round(q*tpq)),'on',m)); ev.append((int(round(q*tpq))+tpq//4,'off',m))
ev.sort(key=lambda e:(e[0], 0 if e[1]=='tempo' else (1 if e[1]=='off' else 2)))
last=0
for t,k,v in ev:
    d=t-last; last=t
    if k=='tempo': tr.append(mido.MetaMessage('set_tempo',tempo=v,time=d))
    elif k=='on': tr.append(mido.Message('note_on',note=v,velocity=90,time=d))
    else: tr.append(mido.Message('note_off',note=v,velocity=0,time=d))
mid.save('prueba.mid')
def seg(q):
    return q*60/100 if q<=8 else 8*60/100+(q-8)*60/140
json.dump([[round(seg(q),3),STD[s-1]+f, 6-s, f] for q,s,f in notas],open('ref_mid.json','w'))
# MusicXML con tablatura (divisions 4) usando chord y backup
pasos=['C','C','D','D','E','F','F','G','G','A','A','B']; alt=[0,1,0,1,0,0,1,0,1,0,1,0]
from collections import defaultdict
porq=defaultdict(list)
for q,s,f in notas: porq[q].append((s,f))
qs=sorted(porq)
x=['<?xml version="1.0" encoding="UTF-8"?>','<!DOCTYPE score-partwise PUBLIC "-//Recordare//DTD MusicXML 3.1 Partwise//EN" "http://www.musicxml.org/dtds/partwise.dtd">','<score-partwise version="3.1"><work><work-title>Prueba XML</work-title></work>',
 '<part-list><score-part id="P1"><part-name>Guitarra</part-name></score-part></part-list><part id="P1">']
x.append('<measure number="1"><attributes><divisions>4</divisions><staff-details><staff-lines>6</staff-lines>'+''.join(f'<staff-tuning line="{i+1}"><tuning-step>{st}</tuning-step><tuning-octave>{o}</tuning-octave></staff-tuning>' for i,(st,o) in enumerate([('E',2),('A',2),('D',3),('G',3),('B',3),('E',4)]))+'</staff-details></attributes>')
x.append('<direction><sound tempo="100"/></direction>')
cur=0.0
for i,q in enumerate(qs):
    if q>cur: x.append(f'<forward><duration>{int(round((q-cur)*4))}</duration></forward>'); cur=q
    if q>=8 and cur<=8 and not any('tempo="140"' in y for y in x):
        pass
    nxt=qs[i+1] if i+1<len(qs) else q+1
    d=max(1,int(round((nxt-q)*4)))
    for j,(s,f) in enumerate(porq[q]):
        m=STD[s-1]+f
        x.append('<note>'+('<chord/>' if j else '')+f'<pitch><step>{pasos[m%12]}</step>'+(f'<alter>1</alter>' if alt[m%12] else '')+f'<octave>{m//12-1}</octave></pitch><duration>{d}</duration><notations><technical><string>{s}</string><fret>{f}</fret></technical></notations></note>')
    cur=q+d/4
x.append('</measure></part></score-partwise>')
open('prueba.musicxml','w').write('\n'.join(x))
json.dump([[round(q*60/100,3),6-s,f] for q,s,f in notas],open('ref_xml.json','w'))
print(len(notas))
