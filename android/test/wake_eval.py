"""Silent check of the wake word detector: how often it catches "Nikhil" and how often it is fooled."""
import json,os,sys,tempfile,numpy as np,win32com.client
from vosk import Model,KaldiRecognizer,SetLogLevel
from faster_whisper.audio import decode_audio
SetLogLevel(-1); m=Model('model/vosk-model-small-en-in-0.4'); rng=np.random.default_rng(1)
NEAR=['nico','nickel','nikita','niki','nicole','nick hill','nick ill','knee kill','nick','nickels']
DECOY=['[unk]','hello','okay','yes','no','the','go','nice','make it','need','call','pickle','nickname','michael','neil','milk','kneel','into','little','click','in a','thank you','michelle','tickle','technical','naked','niche','nikon','vehicle','nicely','equal']
POS=['Nikhil','Hey Nikhil','Nikhil?','Nickhil','Neekhil','Nick hill','Nikhil!','Nee-khil']
NEG=['Hello','Michael','Milk','Nice','Click it','Thank you','Okay','Little','Neil','Make it','In the kitchen','Pickle','Need a hill','Call him','Michelle','Nikon','Niche','What time is it','Come here','No, kill it','Sit down','Tickle','Naked','Technical']
def clip(t,v,r):
    f=os.path.join(tempfile.gettempdir(),'w.wav'); s=win32com.client.Dispatch('SAPI.SpFileStream'); s.Open(f,3); k=win32com.client.Dispatch('SAPI.SpVoice'); k.Voice=k.GetVoices().Item(v); k.Rate=r; k.AudioOutputStream=s; k.Speak(t); s.Close()
    a=np.concatenate([np.zeros(6000),decode_audio(f)*.3,np.zeros(8000)]); os.remove(f); return ((a+rng.normal(0,.0015,len(a)))*32767).astype('<i2').tobytes()
def run(rec,b): rec.Reset(); rec.AcceptWaveform(b); return json.loads(rec.FinalResult())['text']
free=KaldiRecognizer(m,16000); gram=KaldiRecognizer(m,16000,json.dumps(NEAR+['hey '+x for x in NEAR]+DECOY))
C=lambda W:[(t,clip(t,v,r)) for t in W for v in (0,1) for r in (-2,0,2)]
hit=lambda x:any(x.replace('hey ','')==n for n in NEAR)
for name,W in (('SHOULD CATCH',POS),('SHOULD IGNORE',NEG)):
    c=C(W); g=[(t,run(gram,b)) for t,b in c]; fr=[(t,run(free,b)) for t,b in c]
    print(name,'grammar',sum(hit(x) for _,x in g),'free',sum(hit(x) for _,x in fr),'of',len(c))
    bad=[(t,x) for t,x in g if hit(x)!=(W is POS)]; print('  grammar wrong:',bad[:22]); 
    if W is POS: print('  free heard:',sorted({x for _,x in fr}))
