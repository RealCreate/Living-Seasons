"""Makes ref.wav, the sound of the narrator that record.py keeps to: two voices of Kokoro (Apache 2.0) mixed, then lowered.
Needs `pip install kokoro-onnx soundfile`, and kokoro-v1.0.onnx and voices-v1.0.bin from the releases of thewh1teagle/kokoro-onnx here."""
import numpy as np, soundfile as sf
from kokoro_onnx import Kokoro

LOWER = .845
SAY = ["Well now, that is a very long story, and most of it happened before anybody thought of writing things down!",
	"Shall I tell you about the winter when the river stood still?", "Oh, it was a wonderful thing to see. And a terrible one."]

kokoro = Kokoro("kokoro-v1.0.onnx", "voices-v1.0.bin")
voice = .7 * kokoro.get_voice_style("bm_lewis") + .3 * kokoro.get_voice_style("bm_george")
parts = []
for text in SAY:
	x, sr = kokoro.create(text, voice=voice, speed=1 / LOWER, lang="en-gb")
	parts += [x, np.zeros(int(.35 * sr * LOWER))]
x = np.concatenate(parts)
x = np.interp(np.linspace(0, len(x) - 1, int(len(x) / LOWER)), np.arange(len(x)), x)
sf.write("ref.wav", x / abs(x).max() * .8, sr)
