package com.myoutube.minecraftyoutubeplayer.client.player;

import com.mojang.blaze3d.platform.NativeImage;
import org.bytedeco.javacv.FFmpegFrameGrabber;
import org.bytedeco.javacv.Frame;
import org.bytedeco.javacv.Java2DFrameConverter;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.DataLine;
import javax.sound.sampled.SourceDataLine;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.nio.Buffer;
import java.nio.FloatBuffer;
import java.nio.ShortBuffer;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;

public final class VideoDecoder {
    private static final Logger LOGGER = LoggerFactory.getLogger("minecraftyoutubeplayer");

    private static final int OUT_WIDTH = 1280;
    private static final int OUT_HEIGHT = 720;

    private record AudioChunk(byte[] data, int sampleRate, int channels) { }

    private final String streamUrl;
    private final String originalUrl;
    private final AtomicReference<NativeImage> latestImage = new AtomicReference<>();
    private final AtomicInteger frameCounter = new AtomicInteger(0);
    private final BlockingQueue<AudioChunk> audioQueue = new ArrayBlockingQueue<>(128);
    private volatile boolean running = false;

    // ===== Управление =====
    private volatile boolean paused = false;
    private volatile boolean loop = false;
    private volatile float volume = com.myoutube.minecraftyoutubeplayer.client.ModConfig.volume;
    private volatile long seekRequestMicros = -1;
    private volatile long pauseStartedNano = 0;
    private final AtomicLong pauseOffsetNanos = new AtomicLong(0);
    private volatile long positionMicros = 0;
    private volatile long durationMicros = 0;

    private Thread audioThread;
    private Thread videoThread;

    private volatile boolean seeking = false;
    public boolean isSeeking() { return seeking; }

    public VideoDecoder(String streamUrl, String originalUrl) {
        this.streamUrl = streamUrl;
        this.originalUrl = originalUrl != null ? originalUrl : streamUrl;
    }

    public void start() {
        running = true;
        audioThread = new Thread(this::audioLoop, "YT-Audio");
        audioThread.setDaemon(true);
        audioThread.start();

        videoThread = new Thread(this::run, "YT-Video-Decoder");
        videoThread.setDaemon(true);
        videoThread.start();
    }

    /**
     * ВАЖНО: этот метод нужно вызывать из render-потока!
     * Он НЕ закрывает grabber напрямую (это вызывало краш).
     * Он только просит декодер остановиться и ждёт завершения.
     */
    public void stop() {
        running = false;
        if (audioThread != null) audioThread.interrupt();

        // Ждём, пока декодер-поток сам всё корректно закроет
        Thread vt = videoThread;
        if (vt != null) {
            try {
                vt.join(3000);  // максимум 3 секунды ждём
                if (vt.isAlive()) {
                    LOGGER.warn("[Player] Декодер не завершился за 3 сек, прерываем");
                    vt.interrupt();
                    vt.join(1000);
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
        LOGGER.info("[Player] Stop завершён");
    }

    // ===== Методы управления =====
    public void setPaused(boolean p) {
        if (p == paused) return;
        paused = p;
        if (p) {
            pauseStartedNano = System.nanoTime();
            audioQueue.clear();
        } else {
            pauseOffsetNanos.addAndGet(System.nanoTime() - pauseStartedNano);
        }
    }

    public boolean isPaused() { return paused; }

    public void setLoop(boolean l) { loop = l; }
    public boolean isLoop() { return loop; }

    public void setVolume(float v) {
        volume = Math.max(0f, Math.min(1f, v));
        com.myoutube.minecraftyoutubeplayer.client.ModConfig.volume = volume;
    }
    public float getVolume() { return volume; }

    public void seekTo(long micros) { seekRequestMicros = Math.max(0, micros); }
    public long getPositionMicros() { return positionMicros; }
    public long getDurationMicros() { return durationMicros; }

    // ===== АУДИО =====
    private void audioLoop() {
        SourceDataLine line = null;
        try {
            while (running || !audioQueue.isEmpty()) {
                if (paused) { Thread.sleep(50); continue; }
                AudioChunk chunk = audioQueue.poll(100, TimeUnit.MILLISECONDS);
                if (chunk == null) continue;

                if (line == null) {
                    AudioFormat fmt = new AudioFormat(chunk.sampleRate(), 16, chunk.channels(), true, false);
                    if (!AudioSystem.isLineSupported(new DataLine.Info(SourceDataLine.class, fmt))) {
                        LOGGER.warn("[Player] Аудиоформат не поддерживается");
                        audioQueue.clear();
                        break;
                    }
                    line = AudioSystem.getSourceDataLine(fmt);
                    line.open(fmt);
                    line.start();
                    LOGGER.info("[Player] 🔊 Аудио запущено: {} Гц", chunk.sampleRate());
                }
                line.write(chunk.data(), 0, chunk.data().length);
            }
        } catch (Exception e) {
            LOGGER.warn("[Player] Аудио остановлено: {}", e.toString());
        } finally {
            if (line != null) {
                try { line.stop(); line.close(); } catch (Exception ignored) { }
            }
        }
    }

    // ===== ВИДЕО =====
    private void run() {
        FFmpegFrameGrabber grabber = null;
        Java2DFrameConverter converter = new Java2DFrameConverter();
        try {
            // Пауза перед открытием — даём предыдущему декодеру время закрыться
            try { Thread.sleep(500); } catch (InterruptedException ignored) { }

            String currentUrl = streamUrl;
            for (int attempt = 1; attempt <= 3 && running; attempt++) {
                try {
                    // На 2-й и 3-й попытке получаем свежий URL
                    if (attempt > 1) {
                        LOGGER.info("[Player] Получаем новый URL (попытка {})...", attempt);
                        currentUrl = com.myoutube.minecraftyoutubeplayer.client.youtube.VideoUrlParser.getStreamUrl(originalUrl);
                        LOGGER.info("[Player] Получен новый URL: {}...", currentUrl.substring(0, Math.min(80, currentUrl.length())));
                    }

                    grabber = new FFmpegFrameGrabber(currentUrl);
                    grabber.setOption("user_agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64)");
                    grabber.setOption("timeout", "15000000");
                    grabber.setOption("reconnect", "1");
                    grabber.setOption("reconnect_streamed", "1");
                    grabber.setOption("reconnect_delay_max", "5");
                    grabber.setOption("reconnect_at_eof", "0");
                    grabber.setOption("icy", "0");
                    grabber.setOption("headers", "Connection: close\r\n");
                    grabber.setOption("fflags", "+genpts");
                    grabber.setOption("analyzeduration", "1000000");
                    grabber.setOption("probesize", "1000000");

                    LOGGER.info("[Player] Открываем поток (попытка {})", attempt);
                    grabber.start();
                    LOGGER.info("[Player] Поток успешно открыт");
                    break;
                } catch (Exception e) {
                    LOGGER.warn("[Player] Попытка {} не удалась: {}", attempt, e.toString());
                    if (grabber != null) {
                        try { grabber.stop(); grabber.release(); grabber.close(); } catch (Exception ignored) { }
                        grabber = null;
                    }
                    if (attempt == 3 || !running) {
                        throw new Exception("Не удалось открыть видеопоток после 3 попыток", e);
                    }
                    Thread.sleep(2000); // ждём 2 секунды перед следующей попыткой
                }
            }

            if (grabber == null) {
                LOGGER.warn("[Player] Grabber не открыт, выходим");
                return;
            }

            durationMicros = Math.max(0, grabber.getLengthInTime());
            double fps = grabber.getFrameRate();
            if (fps <= 0) fps = 30;
            long frameDurationNanos = (long) (1_000_000_000.0 / fps);
            LOGGER.info("[Player] Поток открыт, fps={}, длительность={} сек", fps, durationMicros / 1_000_000);

            BufferedImage scaled = new BufferedImage(OUT_WIDTH, OUT_HEIGHT, BufferedImage.TYPE_INT_ARGB);
            int[] argb = new int[OUT_WIDTH * OUT_HEIGHT];
            long startNano = System.nanoTime();
            long expectedNextNanos = startNano;

            while (running) {
                // Перемотка
                long seekTo = seekRequestMicros;
                if (seekTo >= 0) {
                    seekRequestMicros = -1;
                    try {
                        grabber.setTimestamp(seekTo);
                        startNano = System.nanoTime();
                        pauseOffsetNanos.set(0);
                        expectedNextNanos = startNano;
                        audioQueue.clear();
                        positionMicros = seekTo;
                        LOGGER.info("[Player] Перемотка на {} сек", seekTo / 1_000_000);
                    } catch (Exception e) {
                        LOGGER.warn("[Player] Ошибка перемотки: {}", e.toString());
                    }
                    continue;
                }

                if (paused) { Thread.sleep(50); continue; }

                Frame frame;
                try {
                    frame = grabber.grab();
                } catch (Exception e) {
                    if (!running) break;
                    LOGGER.warn("[Player] grab() ошибка: {}", e.toString());
                    break;
                }

                if (frame == null) {
                    if (loop) {
                        try { grabber.setTimestamp(0); } catch (Exception ignored) { }
                        startNano = System.nanoTime();
                        pauseOffsetNanos.set(0);
                        audioQueue.clear();
                        positionMicros = 0;
                        continue;
                    }
                    LOGGER.info("[Player] Поток закончился");
                    break;
                }

                if (frame.samples != null) {
                    byte[] bytes = frameToBytes(frame);
                    if (bytes != null) {
                        audioQueue.offer(new AudioChunk(bytes, frame.sampleRate, frame.audioChannels));
                    }
                }

                if (frame.image != null) {
                    if (frame.timestamp > 0) positionMicros = frame.timestamp;
                    long targetNano = startNano + positionMicros * 1000L + pauseOffsetNanos.get();
                    expectedNextNanos = targetNano + frameDurationNanos;

                    long now = System.nanoTime();
                    if (targetNano > now) {
                        long sleepNanos = targetNano - now;
                        Thread.sleep(sleepNanos / 1_000_000, (int) (sleepNanos % 1_000_000));
                    }

                    if (!running) break;

                    BufferedImage img = converter.convert(frame);
                    if (img == null) continue;

                    Graphics2D g = scaled.createGraphics();
                    g.drawImage(img, 0, 0, OUT_WIDTH, OUT_HEIGHT, null);
                    g.dispose();

                    scaled.getRGB(0, 0, OUT_WIDTH, OUT_HEIGHT, argb, 0, OUT_WIDTH);
                    NativeImage ni = new NativeImage(NativeImage.Format.RGBA, OUT_WIDTH, OUT_HEIGHT, false);
                    for (int y = 0; y < OUT_HEIGHT; y++) {
                        int row = y * OUT_WIDTH;
                        for (int x = 0; x < OUT_WIDTH; x++) {
                            int v = argb[row + x];
                            int a = (v >>> 24) & 0xFF;
                            int r = (v >> 16) & 0xFF;
                            int gg = (v >> 8) & 0xFF;
                            int b = v & 0xFF;
                            ni.setPixelABGR(x, y, (a << 24) | (b << 16) | (gg << 8) | r);
                        }
                    }

                    NativeImage old = latestImage.getAndSet(ni);
                    if (old != null) old.close();

                    int n = frameCounter.incrementAndGet();
                    if (n == 1) LOGGER.info("[Player] Декодер: первый кадр расшифрован");
                }
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            LOGGER.info("[Player] Декодер остановлен (interrupt)");
        } catch (Exception e) {
            LOGGER.error("[Player] Ошибка декодера: {}", e.toString(), e);
        } finally {
            try {
                if (converter != null) converter.close();
            } catch (Exception ignored) { }

            if (grabber != null) {
                try {
                    LOGGER.info("[Player] Закрываем grabber из потока декодера...");
                    grabber.stop();
                    grabber.release();
                    grabber.close();
                    LOGGER.info("[Player] Grabber закрыт корректно");
                } catch (Exception e) {
                    LOGGER.warn("[Player] Ошибка закрытия grabber: {}", e.toString());
                }
            }
            LOGGER.info("[Player] Декодер-поток завершён");
        }
    }

    private byte[] frameToBytes(Frame frame) {
        Buffer[] buffers = frame.samples;
        if (buffers == null || buffers.length == 0) return null;
        int ch = frame.audioChannels;
        float vol = volume;

        if (buffers.length == 1) {
            Buffer b = buffers[0];
            short[] arr;
            if (b instanceof ShortBuffer sb) {
                int n = sb.remaining();
                arr = new short[n];
                for (int i = 0; i < n; i++) {
                    arr[i] = (short) Math.max(-32768, Math.min(32767, Math.round((sb.get() / 32768f) * vol * 32767f)));
                }
            } else if (b instanceof FloatBuffer fb) {
                int n = fb.remaining();
                arr = new short[n];
                for (int i = 0; i < n; i++) {
                    arr[i] = (short) Math.max(-32768, Math.min(32767, Math.round(fb.get() * vol * 32767f)));
                }
            } else {
                return null;
            }
            return shortsToBytes(arr);
        }

        int n = buffers[0].remaining();
        short[] out = new short[n * ch];
        for (int c = 0; c < ch && c < buffers.length; c++) {
            Buffer b = buffers[c];
            for (int i = 0; i < n; i++) {
                float v;
                if (b instanceof FloatBuffer fb) v = fb.get(i);
                else if (b instanceof ShortBuffer sb) v = sb.get(i) / 32768f;
                else continue;
                out[i * ch + c] = (short) Math.max(-32768, Math.min(32767, Math.round(v * vol * 32767f)));
            }
        }
        return shortsToBytes(out);
    }

    private static byte[] shortsToBytes(short[] shorts) {
        byte[] bytes = new byte[shorts.length * 2];
        for (int i = 0; i < shorts.length; i++) {
            bytes[i * 2] = (byte) (shorts[i] & 0xFF);
            bytes[i * 2 + 1] = (byte) ((shorts[i] >> 8) & 0xFF);
        }
        return bytes;
    }

    public int getFrameCounter() { return frameCounter.get(); }
    public NativeImage takeLatestImage() { return latestImage.getAndSet(null); }
}