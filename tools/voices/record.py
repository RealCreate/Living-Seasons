"""Speaks lines.txt with Chatterbox (MIT) in our own voice: up to three takes per sentence, until one is good. Every take is checked
by Whisper. Needs `pip install chatterbox-tts "setuptools<81"` and ref.wav, which reference.py makes.
Usage: record.py <folder for the takes> <which of> <how many processes>"""
import json, os, re, sys, warnings
from pathlib import Path
warnings.filterwarnings("ignore")
HERE = Path(__file__).parent

# How a mood is spoken: feeling, how closely it keeps to the pace, the pitch and the liveliness to look for
MOODS = {"warm": (.6, .4, 104, 3), "story": (.75, .35, 108, 4), "calm": (.5, .35, 102, 3), "joy": (1.0, .3, 125, 4), "hush": (.4, .35, 98, 2.5),
	"grave": (.5, .33, 100, 2.5), "sorrow": (.6, .3, 104, 3), "tense": (.75, .35, 104, 3.5), "fierce": (1.0, .3, 122, 4)}


def lines():
	out, now = {}, None
	for line in (HERE / "lines.txt").read_text().splitlines():
		if line.startswith("["):
			now = line[1:line.index("]")]
			bed, title = (p.strip() for p in line.split("]")[1].split("|"))
			out[now] = {"bed": bed, "title": title, "say": []}
		elif line and not line.startswith("#"):
			mood, pause, text = (p.strip() for p in line.split("|"))
			out[now]["say"].append((mood, float(pause), text))
	return out


def words(text):
	return re.sub(r"[^a-z' ]", " ", text.lower().replace("40", "forty").replace("41st", "forty first").replace("210", "two hundred and ten")).split()


def wrong(said, heard):
	a, b = words(said), words(heard)
	row = list(range(len(b) + 1))
	for i, x in enumerate(a, 1):
		last, row[0] = row[:], i
		for j, y in enumerate(b, 1):
			row[j] = min(last[j] + 1, row[j - 1] + 1, last[j - 1] + (x != y))
	return row[-1] / max(1, len(a))


def score(mood, take):
	_, _, pitch, lively = MOODS[mood]
	return take["wrong"] * 40 + (6 if take["pitch"] == 0 else abs(take["pitch"] - pitch) / 8 + abs(take["lively"] - lively)) + max(0, take["slow"] - .75) * 8


if __name__ == "__main__":
	import librosa, numpy as np, soundfile as sf, torch
	from chatterbox.tts import ChatterboxTTS
	from transformers import pipeline
	folder, part, parts = Path(sys.argv[1]), int(sys.argv[2]), int(sys.argv[3])
	folder.mkdir(exist_ok=True)
	torch.set_num_threads(2)
	voice = ChatterboxTTS.from_pretrained("cpu")
	voice.prepare_conditionals(str(HERE / "ref.wav"))
	ear = pipeline("automatic-speech-recognition", "openai/whisper-small.en")
	todo = [(id, i, *s) for id, l in lines().items() for i, s in enumerate(l["say"])][part::parts]
	for id, i, mood, _, text in todo:
		best = 99
		for take in range(3):
			file = folder / f"{id}-{i}-{take}.wav"
			if best < (2.5 if take < 2 else 4):
				break
			if file.with_suffix(".json").exists():
				best = min(best, score(mood, json.loads(file.with_suffix(".json").read_text())))
				continue
			torch.manual_seed(1000 * take + 7 * i + len(text))
			x = voice.generate(text, exaggeration=MOODS[mood][0], cfg_weight=MOODS[mood][1]).numpy()[0]
			heard = ear({"raw": librosa.resample(x, orig_sr=voice.sr, target_sr=16000), "sampling_rate": 16000})["text"]
			f, v, _ = librosa.pyin(x.astype(float), fmin=45, fmax=350, sr=voice.sr, hop_length=1024)
			f = f[v]
			pitch = float(np.median(f)) if len(f) > 4 else 0
			info = {"wrong": wrong(text, heard), "heard": heard, "pitch": pitch, "lively": float(np.std(12 * np.log2(f / pitch))) if pitch else 0,
				"slow": len(librosa.effects.trim(x, top_db=38)[0]) / voice.sr / len(words(text))}
			sf.write(file, x, voice.sr)
			file.with_suffix(".json").write_text(json.dumps(info))
			best = min(best, score(mood, info))
			print(id, i, take, round(best, 1), info, flush=True)
