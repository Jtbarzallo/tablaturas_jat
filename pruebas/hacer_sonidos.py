# Guitarras de verdad para la app: Meta Open Sound (CC0), cuerda por cuerda, con dos fuerzas; y cuerdas apagadas de Shinyguitar (Karoryfer, CC0).
# hacer_sonidos.py CARPETA_GRABACIONES CANCION_DE_REFERENCIA_ACERO REFERENCIA_NYLON
import subprocess,sys,os,re,glob,numpy as np
from scipy.signal import fftconvolve
GS,RA,RN=sys.argv[1:4];SR=22050;OUT=os.path.join(os.path.dirname(os.path.abspath(__file__)),'..','android','app','src','main','assets')
rd=lambda f:np.frombuffer(subprocess.run(['ffmpeg','-v','error','-i',f,'-f','f32le','-ac','1','-ar',str(SR),'-'],capture_output=True,check=True).stdout,'f4').astype('f8')
NC={'C':0,'D':2,'E':4,'F':5,'G':7,'A':9,'B':11};CU={'LowE':40,'A':45,'D':50,'G':55,'B':59,'HighE':64};c=80*2**(np.arange(0,22)/3);fr=np.fft.rfftfreq(8192,1/SR)
def lar(x):P=np.mean([np.abs(np.fft.rfft(x[i:i+8192]*np.hanning(8192)))**2 for i in range(0,len(x)-8192,5000)],0);return np.array([10*np.log10(P[(fr>=k/1.15)&(fr<k*1.15)].mean()+1e-15) for k in c])
def corta(x):p=abs(x).max();i=max(0,int(np.argmax(abs(x)>p*.05))-20);return x[i:]
for tipo,d,ref,capas in(('acero','mosn/systems/instruments/meta-steel-guitar/ogg',RA,(2,3)),('nylon','mos/systems/instruments/meta-nylon-guitar/ogg',RN,(1,3))):
    T={}
    for f in glob.glob(f'{GS}/{d}/*.ogg'):
        q=re.search(r'String(LowE|HighE|A|D|G|B)_Vel0(\d)\w*?_([A-G])(s?)(\d)_',f);m=12*(int(q[5])+1)+NC[q[3]]+(q[4]=='s');k=(m,int(q[2]));tr=m-CU[q[1]]
        if k not in T or tr<T[k][0]:T[k]=(tr,f)
    X={k:corta(rd(f))[:int(SR*2.7)] for k,(tr,f) in T.items() if k[1] in capas}
    # el color de una guitarra de disco, igual para todas las notas
    todo=np.concatenate([X[k][:SR] for k in sorted(X) if 40<=k[0]<=76]);r=rd(ref);g=lar(r[SR*25:SR*200])-lar(todo);g-=np.average(g[(c>200)&(c<3000)]);g=np.clip(np.convolve(np.pad(g,1,'edge'),[.25,.5,.25],'valid'),-7,7);g[c>8500]=g[c<=8500][-1];h=np.roll(np.fft.irfft(10**(np.interp(np.log2(np.maximum(np.fft.rfftfreq(2048,1/SR),20)),np.log2(c),g)/20)),1024)*np.hanning(2048)
    for f in glob.glob(f'{OUT}/{tipo}/*.pcm'):os.remove(f)
    for n,v in enumerate(capas):
        for m in range(38,85):
            o=min((k for k in X if k[1]==v),key=lambda k:abs(k[0]-m));x=fftconvolve(X[o],h)[1024:1024+len(X[o])];s=2**((m-o[0])/12)
            if m!=o[0]:p=np.arange(0,len(x)-1,s);x=np.interp(p,np.arange(len(x)),x)
            x=corta(x);y=x[2200:2200+16384]*np.hanning(16384);F=np.abs(np.fft.rfft(y,1<<18));ff=np.fft.rfftfreq(1<<18,1/SR);f0=440*2**((m-69)/12);w=[]
            for q in(1,2,3):z=(ff>f0*q*.97)&(ff<f0*q*1.03);w.append((F[z].max(),ff[z][F[z].argmax()]/f0/q))
            x=np.interp(np.arange(0,len(x)-1,1/max(w)[1]),np.arange(len(x)),x);rms=np.sqrt((x[:8800]**2).mean());x*=(.15 if n==0 else .17)/rms;x=np.tanh(x/.95)*.95;k=min(len(x),6000);x[-k:]*=np.linspace(1,0,k)**1.5;(x*32767).astype('<i2').tofile(f'{OUT}/{tipo}/{m}{"f" if n else ""}.pcm')
    print(tipo,len(X),'tono dB',np.round(g[::3],1))
M=[corta(rd(f)) for f in sorted(glob.glob(GS+'/karoryfer.shinyguitar/Samples/acoustic/mute_strings*'))];os.makedirs(OUT+'/apagado',exist_ok=True)
for i,x in enumerate(M[::max(1,len(M)//6)][:6]):x=x[:int(SR*.3)]*.55/abs(x).max();x[-1500:]*=np.linspace(1,0,1500);(x*32767).astype('<i2').tofile(f'{OUT}/apagado/{i}.pcm')
