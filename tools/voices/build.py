"""Makes the game files out of the takes that record.py leaves: one sound per moment, livingseasons.voices.json with the times of the
subtitles, and the entries in sounds.json and en_us.json. Run it after every change of lines.txt.
Usage: build.py <folder with the takes>. Needs ffmpeg with libvorbis, and librosa from the setup of record.py."""
import json, subprocess, sys
from pathlib import Path
import librosa, numpy as np, soundfile as sf
from record import HERE, lines, score

RES = HERE.parents[1] / "src/main/resources"
ASSETS = RES / "assets/livingseasons"
HIGHER = 1.07  # than it is recorded: the pitch of the narrator, and a little faster with it
ROOM, ROOM_SECONDS = .11, 2.2


def room(x, sr):
	t = np.arange(int(sr * ROOM_SECONDS)) / sr
	echo = np.convolve(np.random.default_rng(1).normal(size=len(t)) * np.exp(-t * 2.9), np.ones(6) / 6, "same")
	echo[:int(.03 * sr)] = 0
	echo /= np.sqrt((echo ** 2).sum())
	n = len(x) + len(echo)
	return np.pad(x, (0, n - len(x))) + ROOM * np.fft.irfft(np.fft.rfft(x, n) * np.fft.rfft(echo, n), n)


def best(takes, id, i, mood, text):
	if (HERE / f"chosen/{id}-{i}.wav").exists():  # picked by ear, whatever the points say
		return HERE / f"chosen/{id}-{i}.wav"
	found = [(score(mood, json.loads(f.read_text())), json.loads(f.read_text()), f.with_suffix(".wav")) for f in sorted(takes.glob(f"{id}-{i}-?.json"))]
	assert found, f"{id} {i} is not recorded: {text}"
	points, info, file = min(found, key=lambda f: f[0])
	if info["wrong"] > 0:
		print("listen to", file.name, "|", text, "|", info["heard"])
	return file


def main(takes):
	(ASSETS / "sounds/voice").mkdir(parents=True, exist_ok=True)
	book, lang = {}, {}
	for id, moment in lines().items():
		parts, says, at = [], [], 0.0
		for i, (mood, pause, text) in enumerate(moment["say"]):
			x, sr = sf.read(best(takes, id, i, mood, text))
			x = librosa.effects.trim(x, top_db=38)[0]
			x = x / np.sqrt((x[abs(x) > .02] ** 2).mean()) * (.112 if "!" in text else .1)
			parts += [x, np.zeros(int(sr * pause))]
			says.append([round(at, 2), round(at + len(x) / sr / HIGHER, 2)])
			at += (len(x) + len(parts[-1])) / sr / HIGHER
			lang[f"livingseasons.voice.{id}.{i + 1}"] = text
		x = room(librosa.resample(np.concatenate(parts), orig_sr=int(sr * HIGHER), target_sr=sr), sr)
		sf.write("/tmp/voice.wav", x / abs(x).max() * .8, sr)
		subprocess.run(["ffmpeg", "-loglevel", "error", "-y", "-i", "/tmp/voice.wav", "-af", "highpass=f=55,equalizer=f=3000:t=q:w=1:g=1.5,"
			"acompressor=threshold=-18dB:ratio=2:attack=15:release=250,loudnorm=I=-16:TP=-1.5:LRA=11", "-ar", "44100", "-ac", "1", "-c:a", "libvorbis", "-q:a", "4",
			"-map_metadata", "-1", str(ASSETS / f"sounds/voice/{id}.ogg")], check=True)
		lang[f"livingseasons.voice.{id}"] = moment["title"]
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
