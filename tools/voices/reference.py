"""Makes ref.wav, the sound of the narrator that record.py keeps to: a voice that Qwen3-TTS (Apache 2.0) makes up from a description,
reading the first lines of "wake". Those are in the game just as they are here. It is not made again unless the narrator changes.
Needs `pip install qwen-tts soundfile`, and the model Qwen/Qwen3-TTS-12Hz-1.7B-VoiceDesign, downloaded on the first run."""
import soundfile as sf, torch
from qwen_tts import Qwen3TTSModel
from record import OPENING

VOICE = ("An old, wise king with a very deep, resonant bass voice that rings in the chest. British accent. Calm, warm and gentle, completely relaxed, "
	"never strained. He speaks slowly, with long natural pauses, like a father telling his child a story under the stars.")

voice = Qwen3TTSModel.from_pretrained("Qwen/Qwen3-TTS-12Hz-1.7B-VoiceDesign", device_map="cpu", dtype=torch.bfloat16)
torch.manual_seed(2)
x, sr = voice.generate_voice_design(text=OPENING, language="English", instruct=VOICE)
sf.write("ref.wav", x[0], sr)
