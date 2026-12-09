import os
os.environ["ONNX_PROVIDER"] = "CPUExecutionProvider"
import io
import tempfile
import urllib.request
import zipfile
import soundfile as sf
import numpy as np
from fastapi import FastAPI, UploadFile, File, Form, Response, HTTPException
from fastapi.middleware.cors import CORSMiddleware
from pydantic import BaseModel
from typing import Optional
from faster_whisper import WhisperModel
from kokoro_onnx import Kokoro
from piper import PiperVoice, SynthesisConfig

app = FastAPI(title="Vesper Local Voice Service", version="1.1.0")

app.add_middleware(
    CORSMiddleware,
    allow_origins=["*"],
    allow_credentials=True,
    allow_methods=["*"],
    allow_headers=["*"],
)

# Paths to models
BASE_DIR = os.path.dirname(__file__)
MODELS_DIR = os.path.join(BASE_DIR, "models")
KOKORO_MODEL = os.path.join(MODELS_DIR, "kokoro-v1.0.onnx")
KOKORO_VOICES = os.path.join(MODELS_DIR, "voices-v1.0.bin")

PIPER_DIR = os.path.join(MODELS_DIR, "piper")
PIPER_MODEL = os.path.join(PIPER_DIR, "en_US-ryan-medium.onnx")
PIPER_CONFIG = os.path.join(PIPER_DIR, "en_US-ryan-medium.onnx.json")

# Lazy/global model handles
whisper_model: Optional[WhisperModel] = None
kokoro_tts: Optional[Kokoro] = None
piper_voice: Optional[PiperVoice] = None

def get_whisper():
    global whisper_model
    if whisper_model is None:
        print("[Vesper Voice] Loading Faster-Whisper (base.en, INT8 CPU)...")
        whisper_model = WhisperModel("base.en", device="cpu", compute_type="int8")
        print("[Vesper Voice] Faster-Whisper loaded successfully.")
    return whisper_model

def ensure_piper_model():
    os.makedirs(PIPER_DIR, exist_ok=True)
    if os.path.exists(PIPER_MODEL) and os.path.exists(PIPER_CONFIG):
        return

    # Check local Verity installation first
    verity_jar = r"C:\Users\Frost\AppData\Roaming\PrismLauncher\instances\Verity\minecraft\mods\verity-6.0.0.jar"
    if os.path.exists(verity_jar):
        print(f"[Vesper Voice] Extracting Ryan model from Verity jar: {verity_jar}...")
        try:
            with zipfile.ZipFile(verity_jar) as zf:
                piper_zip_data = zf.read("assets/verity/tts/piper.zip")
                with zipfile.ZipFile(io.BytesIO(piper_zip_data)) as pzf:
                    for name in ["en_US-ryan-medium.onnx", "en_US-ryan-medium.onnx.json"]:
                        target_file = os.path.join(PIPER_DIR, name)
                        with open(target_file, "wb") as f:
                            f.write(pzf.read(name))
            print("[Vesper Voice] Extracted Piper Ryan model successfully from Verity.")
            return
        except Exception as ex:
            print(f"[Vesper Voice] Could not extract from Verity jar: {ex}")

    # Fallback: Download from HuggingFace
    print("[Vesper Voice] Downloading Piper Ryan model from HuggingFace...")
    urls = {
        PIPER_MODEL: "https://huggingface.co/rhasspy/piper-voices/resolve/main/en/en_US/ryan/medium/en_US-ryan-medium.onnx",
        PIPER_CONFIG: "https://huggingface.co/rhasspy/piper-voices/resolve/main/en/en_US/ryan/medium/en_US-ryan-medium.onnx.json"
    }
    for file_path, url in urls.items():
        if not os.path.exists(file_path):
            print(f"Downloading {url} -> {file_path}...")
            urllib.request.urlretrieve(url, file_path)
    print("[Vesper Voice] Piper Ryan model download complete.")

def get_piper():
    global piper_voice
    if piper_voice is None:
        ensure_piper_model()
        print("[Vesper Voice] Loading Piper Ryan TTS (en_US-ryan-medium)...")
        piper_voice = PiperVoice.load(PIPER_MODEL, config_path=PIPER_CONFIG)
        print("[Vesper Voice] Piper Ryan TTS loaded successfully.")
    return piper_voice

def get_kokoro():
    global kokoro_tts
    if kokoro_tts is None:
        if not os.path.exists(KOKORO_MODEL) or not os.path.exists(KOKORO_VOICES):
            import download_models
            for name, url in download_models.FILES.items():
                download_models.download_file(name, url)

        print("[Vesper Voice] Loading Kokoro-82M ONNX TTS...")
        kokoro_tts = Kokoro(KOKORO_MODEL, KOKORO_VOICES)
        print("[Vesper Voice] Kokoro TTS loaded successfully.")
    return kokoro_tts

class SpeechRequest(BaseModel):
    input: str
    voice: Optional[str] = "am_michael"
    speed: Optional[float] = 1.0
    model: Optional[str] = "auto"

@app.get("/health")
def health():
    return {
        "status": "ok",
        "stt": "faster-whisper (base.en)",
        "tts": "kokoro-82M (default: am_michael) & piper (ryan)",
        "default_voice": "am_michael"
    }

@app.get("/v1/audio/voices")
def list_voices():
    return {
        "voices": [
            "am_michael",
            "af_heart",
            "am_adam",
            "af_bella",
            "bm_george",
            "bf_alice",
            "af_sarah",
            "ryan"
        ]
    }

@app.post("/v1/audio/transcriptions")
async def transcribe_audio(
    file: Optional[UploadFile] = File(None),
):
    if file is None:
        raise HTTPException(status_code=400, detail="No audio file provided.")

    content = await file.read()
    if not content:
        return {"text": ""}

    whisper = get_whisper()
    try:
        audio_data, sample_rate = sf.read(io.BytesIO(content), dtype="float32")
        # If stereo, downmix to mono
        if audio_data.ndim > 1:
            audio_data = audio_data.mean(axis=1)

        segments, info = whisper.transcribe(audio_data, beam_size=1, language="en", vad_filter=True)
        text_parts = [segment.text.strip() for segment in segments]
        full_text = " ".join(text_parts).strip()
        print(f"[Vesper STT] Transcribed ({info.duration:.2f}s): \"{full_text}\"")
        return {"text": full_text}
    except Exception as ex:
        print(f"[Vesper STT Error]: {ex}")
        raise HTTPException(status_code=500, detail=str(ex))

@app.post("/v1/audio/speech")
async def synthesize_speech(req: SpeechRequest):
    text = req.input.strip()
    if not text:
        raise HTTPException(status_code=400, detail="Speech input cannot be empty.")

    voice = (req.voice or "am_michael").strip().lower()
    speed = float(req.speed or 1.0)

    try:
        if voice in ["ryan", "en_us-ryan-medium", "piper"]:
            piper = get_piper()
            syn_config = None
            if speed > 0 and speed != 1.0:
                syn_config = SynthesisConfig(length_scale=1.0 / speed)

            chunks = list(piper.synthesize(text, syn_config=syn_config))
            if not chunks:
                raise HTTPException(status_code=500, detail="Piper returned no audio chunks.")

            audio_arrays = [c.audio_float_array for c in chunks]
            full_audio = np.concatenate(audio_arrays)
            sample_rate = chunks[0].sample_rate

            buf = io.BytesIO()
            sf.write(buf, full_audio, sample_rate, format='WAV', subtype='PCM_16')
            wav_bytes = buf.getvalue()
            return Response(content=wav_bytes, media_type="audio/wav")
        else:
            tts = get_kokoro()
            samples, sample_rate = tts.create(text, voice=voice, speed=speed)
            buf = io.BytesIO()
            sf.write(buf, samples, sample_rate, format='WAV', subtype='PCM_16')
            wav_bytes = buf.getvalue()
            return Response(content=wav_bytes, media_type="audio/wav")
    except Exception as ex:
        print(f"[Vesper TTS Error]: {ex}")
        raise HTTPException(status_code=500, detail=str(ex))

if __name__ == "__main__":
    import uvicorn
    # Warm up models on startup
    get_whisper()
    get_kokoro()
    get_piper()
    print("\n=======================================================")
    print("  Vesper Voice Service listening on http://127.0.0.1:5050")
    print("  - Primary TTS: Kokoro-82M ONNX (Default: am_michael)")
    print("  - Alternate TTS: Piper Ryan (Verity Natural Human Voice)")
    print("  - STT: Faster-Whisper base.en")
    print("=======================================================\n")
    uvicorn.run(app, host="127.0.0.1", port=5050, log_level="info")
