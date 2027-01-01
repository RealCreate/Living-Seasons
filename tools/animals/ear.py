"""Listens for people in the recordings: ear.py <sounds...>. A voice shows as human above 0.3 (puffins and seals sound a bit like people too).
Needs faster-whisper, transformers and ffmpeg, and HF_HUB_DISABLE_XET=1 where only huggingface.co can be reached."""
import sys,glob,subprocess,json,numpy as np,onnxruntime as ort,os
from huggingface_hub import hf_hub_download as get
from faster_whisper import WhisperModel
from faster_whisper.vad import get_speech_timestamps
from transformers.audio_utils import mel_filter_bank,spectrogram,window_function
R=16000
def load(f): return np.frombuffer(subprocess.run(["ffmpeg","-v","error","-i",f,"-ac","1","-ar",str(R),"-f","f32le","-"],capture_output=True).stdout,np.float32).copy()
W=WhisperModel("base",compute_type="int8")
M="onnx-community/ast-finetuned-audioset-10-10-0.4593-ONNX"
try: p=get(M,"onnx/model_quantized.onnx"); c=get(M,"config.json")
except Exception as e: M="Xenova/ast-finetuned-audioset-10-10-0.4593"; p=get(M,"onnx/model_quantized.onnx"); c=get(M,"config.json")
L=json.load(open(c))["id2label"]; S=ort.InferenceSession(p)
MF=mel_filter_bank(num_frequency_bins=257,num_mel_filters=128,min_frequency=20,max_frequency=8000,sampling_rate=R,norm=None,mel_scale="kaldi",triangularize_in_mel_space=True); WN=window_function(400,"hann",periodic=False)
def F(x):
    x=np.pad(x[:R*10],(0,max(0,600-len(x))))
    m=spectrogram(x,WN,frame_length=400,hop_length=160,fft_length=512,power=2.0,center=False,preemphasis=.97,mel_filters=MF,log_mel="log",mel_floor=1.192092955078125e-07,remove_dc_offset=True).T[:1024]
    m=np.pad(m,((0,1024-len(m)),(0,0))); return ((m+4.2677393)/(4.5689974*2)).astype(np.float32)[None]
human={i for i,n in L.items() if any(w in n.lower() for w in("speech","conversation","human voice","shout","laughter","child","narration","giggle","whisper"))}
for f in sys.argv[1:]:
    x=load(f)
    z=1/(1+np.exp(-S.run(None,{S.get_inputs()[0].name:F(x)})[0][0]))
    top=np.argsort(-z)[:3]; h=max(z[int(i)] for i in human)
    seg,_=W.transcribe(np.pad(x,(R//2,R//2)),language="en",vad_filter=False); t=" ".join(f"[{s.start-.5:.1f} {s.text.strip()} ns{s.no_speech_prob:.1f}]" for s in seg)[:110]
    print(f"{os.path.basename(f):32} human {h:.2f} | "+", ".join(f"{L[str(i)]} {z[i]:.2f}" for i in top)+" | "+t,flush=True)
