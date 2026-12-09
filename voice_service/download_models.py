import os
import urllib.request
import sys

MODELS_DIR = os.path.join(os.path.dirname(__file__), "models")
os.makedirs(MODELS_DIR, exist_ok=True)

FILES = {
    "kokoro-v1.0.onnx": "https://github.com/thewh1teagle/kokoro-onnx/releases/download/model-files-v1.1/kokoro-v1.0.onnx",
    "voices-v1.0.bin": "https://github.com/thewh1teagle/kokoro-onnx/releases/download/model-files-v1.1/voices-v1.0.bin"
}

def download_file(name, url):
    target = os.path.join(MODELS_DIR, name)
    if os.path.exists(target) and os.path.getsize(target) > 10000:
        print(f"[Kokoro] Model file '{name}' already exists ({os.path.getsize(target):,} bytes).")
        return target

    print(f"[Kokoro] Downloading '{name}' from {url}...")
    def report_hook(block_num, block_size, total_size):
        downloaded = block_num * block_size
        if total_size > 0:
            percent = downloaded / total_size * 100
            sys.stdout.write(f"\r  -> Progress: {percent:.1f}% ({downloaded // (1024*1024)}MB / {total_size // (1024*1024)}MB)")
            sys.stdout.flush()

    urllib.request.urlretrieve(url, target, reporthook=report_hook)
    print(f"\n[Kokoro] Successfully saved to '{target}'.")
    return target

if __name__ == "__main__":
    for name, url in FILES.items():
        download_file(name, url)
    print("[Kokoro] All voice models ready!")

