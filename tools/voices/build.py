"""Makes the game files out of the best takes that record.py leaves: one sound per moment, livingseasons.voices.json with the times of the
subtitles, and the entries in sounds.json and en_us.json. Run it after every change of lines.txt.
Usage: build.py <folder with the takes>. Needs ffmpeg with libvorbis, and the setup of record.py."""
import difflib, json, os, subprocess, sys
from pathlib import Path
import librosa, numpy as np, soundfile as sf
from record import HERE, lines, pieces, score, spoken, words

RES = HERE.parents[1] / "src/main/resources"
ASSETS = RES / "assets/livingseasons"
ROOM, ROOM_SECONDS = .09, 2.2
REST = 1.3  # times the pauses in lines.txt


def room(x, sr):
	t = np.arange(int(sr * ROOM_SECONDS)) / sr
	echo = np.convolve(np.random.default_rng(1).normal(size=len(t)) * np.exp(-t * 2.9), np.ones(6) / 6, "same")
	echo[:int(.03 * sr)] = 0
	echo /= np.sqrt((echo ** 2).sum())
	n = len(x) + len(echo)
	return np.pad(x, (0, n - len(x))) + ROOM * np.fft.irfft(np.fft.rfft(x, n) * np.fft.rfft(echo, n), n)


def best(takes, id, i, say):
	found = [(score(say, json.loads(f.read_text())), f) for f in sorted(takes.glob(f"{id}-{i}-?.json"))]
	assert found, f"{id} {i} is not recorded: {spoken(say)}"
	points, file = min(found, key=lambda f: f[0])
	info = json.loads(file.read_text())
	if info["wrong"] or points > 4:
		print("listen to", file.stem, round(points, 1), "|", spoken(say).replace("\n\n", " "), "|", info["heard"])
	return file.with_suffix(".wav")


def times(ear, x, sr, say):
	"""When each line of this piece begins and ends."""
	if len(say) == 1:
		return [[0, len(x) / sr]]
	said = [(w, n) for n, (_, _, text) in enumerate(say) for w in words(text)]
	heard = [(w, c["timestamp"]) for c in ear({"raw": librosa.resample(x, orig_sr=sr, target_sr=16000), "sampling_rate": 16000}, return_timestamps="word")["chunks"]
		for w in words(c["text"])]
	begins = {}
	for a, b, n in difflib.SequenceMatcher(None, [w for w, _ in said], [w for w, _ in heard], False).get_matching_blocks():
		for k in range(n):
			begins.setdefault(said[a + k][1], heard[b + k][1][0])
	quiet = [((a[1] + b[0]) / 2 / sr, a[1] / sr, b[0] / sr) for a, b in (lambda l: zip(l, l[1:]))(librosa.effects.split(x, top_db=30, frame_length=1024, hop_length=256))]
	out, start = [], 0
	for n in range(1, len(say)):
		about = begins.get(n, start + .5)
		_, end, next = min(quiet, key=lambda q: abs(q[2] - about))
		if abs(next - about) > .8 or end <= start:
			print("look at the times of", say[n][2], about, next)
			end = next = max(about, start + .3)
		out.append([start, end])
		start = next
	return out + [[start, len(x) / sr]]


def main(takes):
	from transformers import pipeline
	ear = pipeline("automatic-speech-recognition", os.environ.get("EAR_MODEL", "openai/whisper-small.en"))
	(ASSETS / "sounds/voice").mkdir(parents=True, exist_ok=True)
	book, lang = {}, {}
	for id, moment in lines().items():
		parts, says, at = [], [], 0.0
		todo = [(best(takes, id, i, say), say) for i, say in pieces(moment["say"], 7 if id == "wake" else 0)]
		if id == "wake":
			todo.insert(0, (HERE / "ref.wav", moment["say"][:7]))
		for file, say in todo:
			x, sr = sf.read(file)
			x = librosa.effects.trim(x, top_db=40)[0]
			x = x / np.sqrt((x[abs(x) > .02] ** 2).mean()) * (.112 if "!" in say[0][2] else .1)
			soft = int(.02 * sr)
			x[:soft] *= np.linspace(0, 1, soft)
			x[-soft:] *= np.linspace(1, 0, soft)
			says += [[round(float(at + a), 2), round(float(at + b), 2)] for a, b in times(ear, x, sr, say)]
			parts += [x, np.zeros(int(sr * say[-1][1] * REST))]
			at += (len(x) + len(parts[-1])) / sr
		x = room(np.concatenate(parts), sr)
		sf.write("/tmp/voice.wav", x / abs(x).max() * .8, sr)
		subprocess.run(["ffmpeg", "-loglevel", "error", "-y", "-i", "/tmp/voice.wav", "-af", "highpass=f=45,equalizer=f=110:t=q:w=0.8:g=1.5,"
			"acompressor=threshold=-18dB:ratio=1.7:attack=20:release=300,loudnorm=I=-16:TP=-1.5:LRA=11", "-ar", "44100", "-ac", "1", "-c:a", "libvorbis", "-q:a", "4",
			"-map_metadata", "-1", str(ASSETS / f"sounds/voice/{id}.ogg")], check=True)
		lang[f"livingseasons.voice.{id}"] = moment["title"]
		for n, (_, _, text) in enumerate(moment["say"], 1):
			lang[f"livingseasons.voice.{id}.{n}"] = text
		book[id] = {"bed": moment["bed"], "seconds": round(at, 2), "says": says}
	(RES / "livingseasons.voices.json").write_text(json.dumps(book, indent="\t") + "\n")
	put(ASSETS / "sounds.json", "voice.", {f"voice.{id}": {"sounds": [{"name": f"livingseasons:voice/{id}", "stream": True}]} for id in book})
	put(ASSETS / "lang/en_us.json", "livingseasons.voice.", lang)
	print(len(book), "moments,", round(sum(b["seconds"] for b in book.values())), "seconds")


def put(file, prefix, new):
	"""Replaces everything with this prefix, and leaves the rest of the file as it is."""
	old = {k: v for k, v in json.loads(file.read_text()).items() if not k.startswith(prefix)}
	file.write_text(json.dumps(old | new, indent=2, ensure_ascii=False) + "\n")


if __name__ == "__main__":
	main(Path(sys.argv[1]))
