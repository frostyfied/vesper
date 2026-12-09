package dev.vesper.client.voice;

import dev.vesper.Vesper;

import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.DataLine;
import javax.sound.sampled.LineUnavailableException;
import javax.sound.sampled.TargetDataLine;
import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;

/**
 * Microphone audio recorder using Java Sound API.
 * Captures 16kHz 16-bit mono PCM audio and packages it into a compliant WAV byte stream
 * optimized for Faster-Whisper speech recognition.
 */
public class VesperVoiceRecorder {
	private static final VesperVoiceRecorder INSTANCE = new VesperVoiceRecorder();

	public static final float SAMPLE_RATE = 16000.0f;
	public static final int SAMPLE_SIZE_IN_BITS = 16;
	public static final int CHANNELS = 1;
	public static final boolean SIGNED = true;
	public static final boolean BIG_ENDIAN = false;

	private static final AudioFormat FORMAT = new AudioFormat(
		SAMPLE_RATE,
		SAMPLE_SIZE_IN_BITS,
		CHANNELS,
		SIGNED,
		BIG_ENDIAN
	);

	private TargetDataLine targetLine;
	private ByteArrayOutputStream pcmStream;
	private Thread captureThread;
	private volatile boolean recording = false;

	public static VesperVoiceRecorder getInstance() {
		return INSTANCE;
	}

	private VesperVoiceRecorder() {
	}

	/**
	 * Starts recording audio from the default system microphone.
	 *
	 * @return true if recording successfully started, false otherwise.
	 */
	public synchronized boolean startRecording() {
		if (this.recording) {
			return false;
		}

		try {
			DataLine.Info info = new DataLine.Info(TargetDataLine.class, FORMAT);
			if (!AudioSystem.isLineSupported(info)) {
				Vesper.LOGGER.warn("Microphone audio format (16kHz 16-bit mono) not supported by system audio lines.");
				return false;
			}

			this.targetLine = (TargetDataLine) AudioSystem.getLine(info);
			this.targetLine.open(FORMAT);
			this.targetLine.start();

			this.pcmStream = new ByteArrayOutputStream();
			this.recording = true;

			this.captureThread = new Thread(() -> {
				byte[] buffer = new byte[2048];
				while (this.recording) {
					int read = this.targetLine.read(buffer, 0, buffer.length);
					if (read > 0) {
						synchronized (this.pcmStream) {
							this.pcmStream.write(buffer, 0, read);
						}
					}
				}
			}, "Vesper-Voice-Recorder");
			this.captureThread.setDaemon(true);
			this.captureThread.start();

			return true;
		} catch (LineUnavailableException ex) {
			Vesper.LOGGER.error("Failed to acquire microphone target line: {}", ex.getMessage());
			this.recording = false;
			return false;
		} catch (Exception ex) {
			Vesper.LOGGER.error("Unexpected error initializing voice recording", ex);
			this.recording = false;
			return false;
		}
	}

	/**
	 * Stops recording and packages the captured PCM data into a RIFF WAV container.
	 *
	 * @return WAV audio byte array, or null if no recording was active.
	 */
	public synchronized byte[] stopRecording() {
		if (!this.recording) {
			return null;
		}

		this.recording = false;

		if (this.targetLine != null) {
			try {
				this.targetLine.stop();
				this.targetLine.close();
			} catch (Exception ignored) {
			}
		}

		if (this.captureThread != null) {
			try {
				this.captureThread.join(300);
			} catch (InterruptedException ignored) {
			}
			this.captureThread = null;
		}

		byte[] rawPcm = this.pcmStream != null ? this.pcmStream.toByteArray() : new byte[0];
		this.pcmStream = null;

		if (rawPcm.length == 0) {
			return null;
		}

		return wrapPcmInWav(rawPcm, (int) SAMPLE_RATE, CHANNELS, SAMPLE_SIZE_IN_BITS);
	}

	public boolean isRecording() {
		return this.recording;
	}

	/**
	 * Packages raw linear PCM audio bytes into a standard 44-byte RIFF WAV container.
	 */
	public static byte[] wrapPcmInWav(byte[] pcmData, int sampleRate, int channels, int bitsPerSample) {
		int byteRate = sampleRate * channels * (bitsPerSample / 8);
		int blockAlign = channels * (bitsPerSample / 8);
		int dataLength = pcmData.length;
		int totalLength = 36 + dataLength;

		ByteBuffer buffer = ByteBuffer.allocate(44 + dataLength);
		buffer.order(ByteOrder.LITTLE_ENDIAN);

		// RIFF header
		buffer.put((byte) 'R').put((byte) 'I').put((byte) 'F').put((byte) 'F');
		buffer.putInt(totalLength);
		buffer.put((byte) 'W').put((byte) 'A').put((byte) 'V').put((byte) 'E');

		// "fmt " sub-chunk
		buffer.put((byte) 'f').put((byte) 'm').put((byte) 't').put((byte) ' ');
		buffer.putInt(16); // Subchunk1Size for PCM
		buffer.putShort((short) 1); // AudioFormat: 1 = PCM
		buffer.putShort((short) channels);
		buffer.putInt(sampleRate);
		buffer.putInt(byteRate);
		buffer.putShort((short) blockAlign);
		buffer.putShort((short) bitsPerSample);

		// "data" sub-chunk
		buffer.put((byte) 'd').put((byte) 'a').put((byte) 't').put((byte) 'a');
		buffer.putInt(dataLength);
		buffer.put(pcmData);

		return buffer.array();
	}
}

