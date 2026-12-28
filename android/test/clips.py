"""Makes silent test recordings. Nothing is played aloud. Usage: clips.py OUT_DIR "phrase|phrase" """
import sys,os,numpy as np,win32com.client
from faster_whisper.audio import decode_audio
for i,p in enumerate(sys.argv[2].split('|')):
    w=os.path.join(sys.argv[1],f'{i}.wav'); s=win32com.client.Dispatch('SAPI.SpFileStream'); s.Open(w,3); v=win32com.client.Dispatch('SAPI.SpVoice'); v.Voice=v.GetVoices().Item(i%2); v.AudioOutputStream=s; v.Speak(p); s.Close()
    a=np.concatenate([np.zeros(4000),decode_audio(w)*0.3,np.zeros(8000)]); a=a+np.random.normal(0,.0015,len(a)); (a*32767).astype('<i2').tofile(os.path.join(sys.argv[1],f'{i}.pcm')); os.remove(w)
