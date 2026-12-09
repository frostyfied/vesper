package dev.vesper.client.voice;

import dev.vesper.Vesper;
import dev.vesper.entity.VesperEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;

import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioInputStream;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.DataLine;
import javax.sound.sampled.SourceDataLine;
import java.io.ByteArrayInputStream;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * High-fidelity client audio player with dynamic 3D spatial panning and distance attenuation.
 * Converts TTS audio streams into real-time stereo output oriented toward the companion entity.
 */
public class VesperVoicePlayer {
	private static final VesperVoicePlayer INSTANCE = new VesperVoicePlayer();

	private static final float MAX_AUDIBLE_DISTANCE = 32.0f;

	private Thread playbackThread;
	private SourceDataLine activeLine;
	private final AtomicBoolean stopRequested = new AtomicBoolean(false);

	public static VesperVoicePlayer getInstance() {
		return INSTANCE;
	}

	private VesperVoicePlayer() {
	}

	/**
	 * Stops any currently active voice playback immediately.
	 */
	public synchronized void stop() {
		this.stopRequested.set(true);
		if (this.activeLine != null) {
			try {
				this.activeLine.stop();
				this.activeLine.close();
			} catch (Exception ignored) {
			}
			this.activeLine = null;
		}
		if (this.playbackThread != null) {
			this.playbackThread.interrupt();
			this.playbackThread = null;
		}
	}

	/**
	 * Plays speech audio from a WAV byte array, with optional real-time 3D spatial audio panning.
	 *
	 * @param wavBytes WAV audio data (typically 24kHz 16-bit mono or stereo).
	 * @param companion The companion entity originating the voice, or null for non-spatial playback.
	 * @param positional Whether to calculate dynamic 3D stereo panning and distance attenuation.
	 */
	public synchronized void play(byte[] wavBytes, VesperEntity companion, boolean positional) {
		stop();
		this.stopRequested.set(false);

		if (wavBytes == null || wavBytes.length <= 44) {
			return;
		}

		this.playbackThread = new Thread(() -> {
			try (AudioInputStream inStream = AudioSystem.getAudioInputStream(new ByteArrayInputStream(wavBytes))) {
				AudioFormat srcFormat = inStream.getFormat();
				float sampleRate = srcFormat.getSampleRate() > 0 ? srcFormat.getSampleRate() : 24000.0f;

				// Output format is always 16-bit signed stereo little-endian for spatial panning
				AudioFormat outFormat = new AudioFormat(
					sampleRate,
					16,
					2,
					true,
					false
				);

				DataLine.Info info = new DataLine.Info(SourceDataLine.class, outFormat);
				SourceDataLine line = (SourceDataLine) AudioSystem.getLine(info);
				synchronized (this) {
					if (this.stopRequested.get()) {
						return;
					}
					this.activeLine = line;
				}

				line.open(outFormat, 8192);
				line.start();

				int srcChannels = srcFormat.getChannels();
				int srcBytesPerSample = srcFormat.getSampleSizeInBits() / 8;
				int srcFrameSize = srcChannels * srcBytesPerSample;

				// Read in chunks of 512 frames (~21ms at 24kHz) to allow smooth spatial parameter updates
				int framesPerChunk = 512;
				byte[] srcBuffer = new byte[framesPerChunk * srcFrameSize];
				byte[] outBuffer = new byte[framesPerChunk * 4]; // 2 channels * 2 bytes = 4 bytes per frame

				while (!this.stopRequested.get()) {
					int bytesRead = inStream.read(srcBuffer, 0, srcBuffer.length);
					if (bytesRead <= 0) {
						break;
					}

					int framesRead = bytesRead / srcFrameSize;

					// Calculate spatial gains for this audio slice
					double leftGain = 1.0;
					double rightGain = 1.0;

					if (positional && companion != null && companion.isAlive()) {
						SpatialGains gains = calculateSpatialGains(companion);
						leftGain = gains.left();
						rightGain = gains.right();
					}

					// Process frames and apply spatial gains
					int outIdx = 0;
					for (int f = 0; f < framesRead; f++) {
						short monoSample;
						if (srcChannels == 1) {
							int byteIdx = f * 2;
							monoSample = (short) ((srcBuffer[byteIdx] & 0xFF) | (srcBuffer[byteIdx + 1] << 8));
						} else {
							// Stereo source: downmix to mono before spatial re-panning
							int byteIdx = f * 4;
							short sL = (short) ((srcBuffer[byteIdx] & 0xFF) | (srcBuffer[byteIdx + 1] << 8));
							short sR = (short) ((srcBuffer[byteIdx + 2] & 0xFF) | (srcBuffer[byteIdx + 3] << 8));
							monoSample = (short) ((sL + sR) / 2);
						}

						int outL = (int) Math.round(monoSample * leftGain);
						int outR = (int) Math.round(monoSample * rightGain);

						// Clamp to 16-bit signed range
						short clampedL = (short) Math.max(-32768, Math.min(32767, outL));
						short clampedR = (short) Math.max(-32768, Math.min(32767, outR));

						outBuffer[outIdx++] = (byte) (clampedL & 0xFF);
						outBuffer[outIdx++] = (byte) ((clampedL >> 8) & 0xFF);
						outBuffer[outIdx++] = (byte) (clampedR & 0xFF);
						outBuffer[outIdx++] = (byte) ((clampedR >> 8) & 0xFF);
					}

					line.write(outBuffer, 0, outIdx);
				}

				if (!this.stopRequested.get()) {
					line.drain();
				}
				line.stop();
				line.close();
			} catch (Exception ex) {
				if (!this.stopRequested.get()) {
					Vesper.LOGGER.error("Error during companion voice audio playback", ex);
				}
			} finally {
				synchronized (this) {
					if (this.activeLine != null) {
						try {
							this.activeLine.close();
						} catch (Exception ignored) {
						}
						this.activeLine = null;
					}
				}
			}
		}, "Vesper-Voice-Player");

		this.playbackThread.setDaemon(true);
		this.playbackThread.start();
	}

	private record SpatialGains(double left, double right) {}

	/**
	 * Computes constant-power stereo panning and smooth distance attenuation
	 * based on companion position relative to the local player camera.
	 */
	private static SpatialGains calculateSpatialGains(VesperEntity companion) {
		Minecraft mc = Minecraft.getInstance();
		LocalPlayer player = mc.player;
		if (player == null || companion.level() != player.level()) {
			return new SpatialGains(1.0, 1.0);
		}

		double dx = companion.getX() - player.getX();
		double dy = companion.getEyeY() - player.getEyeY();
		double dz = companion.getZ() - player.getZ();
		double dist = Math.sqrt(dx * dx + dy * dy + dz * dz);

		if (dist >= MAX_AUDIBLE_DISTANCE) {
			return new SpatialGains(0.0, 0.0);
		}

		// Distance attenuation: smooth quadratic falloff
		double distFactor = Math.max(0.0, 1.0 - (dist / MAX_AUDIBLE_DISTANCE));
		double volume = distFactor * distFactor;

		// Horizontal direction vector
		double hDist = Math.sqrt(dx * dx + dz * dz);
		if (hDist < 0.2) {
			return new SpatialGains(volume, volume);
		}

		// Player camera look and right vectors in horizontal XZ plane
		float yawRad = (float) Math.toRadians(player.getYRot());
		double lookX = -Math.sin(yawRad);
		double lookZ = Math.cos(yawRad);

		// Perpendicular right vector: (-lookZ, lookX)
		double rightX = -lookZ;
		double rightZ = lookX;

		// Normalized horizontal vector to companion
		double ux = dx / hDist;
		double uz = dz / hDist;

		// Dot product with right vector yields pan in [-1.0, 1.0]
		double pan = ux * rightX + uz * rightZ;
		pan = Math.max(-1.0, Math.min(1.0, pan));

		// Constant-power panning law: theta in [0, PI/2]
		double theta = (pan + 1.0) * (Math.PI / 4.0);
		double left = Math.cos(theta) * volume;
		double right = Math.sin(theta) * volume;

		// Subtle head shadow attenuation (15% reduction) if companion is behind the player
		double dotLook = ux * lookX + uz * lookZ;
		if (dotLook < 0.0) {
			left *= 0.88;
			right *= 0.88;
		}

		return new SpatialGains(left, right);
	}
}

