"""Records what is in lines.txt, with the voice of ref.wav. Sentences that belong together are spoken in one go. The voice
copies the pace of what it is given, so it hears ref.wav slowed down for calm and grave parts. Every sentence is recorded three times, listened
to by a speech recognizer and measured, and build.py picks the best.
Usage: record.py <folder for the takes> <part> <parts>. Skips what is there, so it can be stopped and started again.
Needs `pip install qwen-tts librosa soundfile` (Python 3.11) and the model Qwen/Qwen3-TTS-12Hz-1.7B-Base (Apache 2.0), or its folder in VOICE_MODEL,
and ffmpeg with rubberband."""
import dataclasses, json, os, re, subprocess, sys
from pathlib import Path

HERE = Path(__file__).parent
# How alive the melody of the voice should be, in half steps.
MOODS = {"warm": 3.5, "story": 4, "calm": 3, "joy": 5, "hush": 2.5, "grave": 2.5, "sorrow": 3, "tense": 3.5, "fierce": 4.5}
# How much ref.wav is slowed down for them, and how many words a second should come out.
PACES = {"warm": "easy", "story": "easy", "calm": "slow", "joy": "quick", "hush": "slow", "grave": "slow", "sorrow": "slow", "tense": "easy", "fierce": "quick"}
PACE = {"slow": (1.45, 2.7), "easy": (1.25, 3), "quick": (1, 3.5)}
PITCH = 84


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


def spoken(say):
	return "".join(text + ("\n\n" if pause >= .7 else " ") for _, pause, text in say).strip()


def pieces(say, first=0):
	"""What is spoken in one go, as (number of its first line, its lines): up to a long pause or another pace, but never only a word or two."""
	out = []
	for i, line in enumerate(say[first:], first):
		last = out[-1][1] if out else None
		if last and (PACES[last[0][0]] == PACES[line[0]] and last[-1][1] < .7 or len(words(spoken(last))) < 4 or len(words(line[2])) < 4 and last[-1][1] < 1):
			last.append(line)
		else:
			out.append((i, [line]))
	return out


# What ref.wav says.
OPENING = spoken(lines()["wake"]["say"][:7])


def words(text):
	text = text.lower().replace("41st", "forty first").replace("40", "forty").replace("210", "two hundred and ten").replace("-", " ").replace("\u2019", "'")
	return re.sub(r"[^a-z' ]", " ", text).split()


def wrong(said, heard):
	a, b = words(said), words(heard)
	row = list(range(len(b) + 1))
	for i, x in enumerate(a, 1):
		last, row[0] = row[:], i
		for j, y in enumerate(b, 1):
			row[j] = min(last[j] + 1, row[j - 1] + 1, last[j - 1] + (x != y))
	return row[-1]


def score(say, take):
	"""Lower is better: wrong words, another voice, too high, too flat or too wild, rushed, or a hole in it."""
	want = sum(MOODS[mood] for mood, _, _ in say) / len(say)
	return (take["wrong"] * 2 + max(0, .99 - take["same"]) * 300 + max(0, take["pitch"] - PITCH) / 6 + abs(take["lively"] - want)
		+ max(0, take["rate"] - PACE[PACES[say[0][0]]][1]) * 4 + max(0, take["hole"] - 1.8) * 2 + (.88 - take["clear"]) * 10)


def clear(x, sr):
	"""How much the voice rings, from 0 for a whisper to 1 for a flute. A strained voice is below .7."""
	import librosa, numpy as np
	x = librosa.resample(x, orig_sr=sr, target_sr=16000)
	loud, out = .3 * np.sqrt((x ** 2).mean()), []
	for w in librosa.util.frame(x, frame_length=1024, hop_length=512).T:
		if np.sqrt((w ** 2).mean()) > loud:
			w = w - w.mean()
			a = np.correlate(w, w, "full")[1023:]
			out.append(max(a[k] / np.sqrt((w[:-k] ** 2).sum() * (w[k:] ** 2).sum()) for k in range(50, 240)))
	return float(np.median(out))


if __name__ == "__main__":
	import librosa, numpy as np, soundfile as sf, torch
	from qwen_tts import Qwen3TTSModel
	from transformers import pipeline
	folder, part, parts = Path(sys.argv[1]), int(sys.argv[2]), int(sys.argv[3])
	folder.mkdir(exist_ok=True)
	torch.set_num_threads(max(1, (os.cpu_count() or 4) // parts))
	voice = Qwen3TTSModel.from_pretrained(os.environ.get("VOICE_MODEL", "Qwen/Qwen3-TTS-12Hz-1.7B-Base"), device_map="cpu", dtype=torch.bfloat16)
	ear = pipeline("automatic-speech-recognition", os.environ.get("EAR_MODEL", "openai/whisper-small.en"))
	sound = lambda file: voice.create_voice_clone_prompt(ref_audio=str(file), x_vector_only_mode=True)[0].ref_spk_embedding
	me = sound(HERE / "ref.wav")
	ref = {}
	for pace, (slower, _) in PACE.items():
		slow = folder / f"ref-{pace}-{part}.wav"
		subprocess.run(["ffmpeg", "-loglevel", "error", "-y", "-i", str(HERE / "ref.wav"), "-af", f"rubberband=tempo={1 / slower}:formant=preserved", "-ar", "24000", str(slow)], check=True)
		ref[pace] = dataclasses.replace(voice.create_voice_clone_prompt(ref_audio=str(slow), ref_text=OPENING)[0], ref_spk_embedding=me)
	todo = [(id, i, say) for id, moment in lines().items() for i, say in pieces(moment["say"], 7 if id == "wake" else 0)]
	for id, i, say in todo[part::parts]:
		if (folder / f"{id}-{i}-2.json").exists():
			continue
		text = spoken(say)
		torch.manual_seed(i + 1)
		takes, sr = voice.generate_voice_clone(text=[text] * 3, language=["English"] * 3, voice_clone_prompt=[ref[PACES[say[0][0]]]] * 3)
		for take, x in enumerate(takes):
			file = folder / f"{id}-{i}-{take}.wav"
			x = librosa.effects.trim(x, top_db=40)[0]
			sf.write(file, x, sr)
			heard = ear({"raw": librosa.resample(x, orig_sr=sr, target_sr=16000), "sampling_rate": 16000})["text"]
			f, v, _ = librosa.pyin(x.astype(float), fmin=45, fmax=350, sr=sr, hop_length=1024)
			f, loud = f[v], librosa.effects.split(x, top_db=32)
			pitch = float(np.median(f)) if len(f) else 0
			info = {"wrong": wrong(text, heard), "heard": heard, "pitch": pitch, "lively": float(np.std(12 * np.log2(f / pitch))) if len(f) else 0,
				"same": float(torch.cosine_similarity(me.float().flatten(), sound(file).float().flatten(), 0)), "seconds": len(x) / sr, "clear": clear(x, sr),
				"rate": float(len(words(text)) / (sum(b - a for a, b in loud) / sr)), "hole": float(max([(b[0] - a[1]) / sr for a, b in zip(loud, loud[1:])] or [0]))}
			file.with_suffix(".json").write_text(json.dumps(info))
			print("TAKE", id, i, take, round(score(say, info), 1), {k: round(v, 2) for k, v in info.items() if k != "heard"}, flush=True)
