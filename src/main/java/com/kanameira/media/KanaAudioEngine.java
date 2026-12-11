package com.kanameira.media;

import com.kanameira.config.KanaMeiraConfig;
import javazoom.jl.decoder.Bitstream;
import javazoom.jl.decoder.Decoder;
import javazoom.jl.decoder.Header;
import javazoom.jl.decoder.SampleBuffer;
import org.lwjgl.BufferUtils;
import org.lwjgl.openal.AL10;

import java.io.BufferedInputStream;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.ByteBuffer;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Pemutar audio native menggunakan LWJGL OpenAL + JLayer MP3 Decoder.
 * Dirancang khusus agar berjalan stabil di Android / Zalith Launcher tanpa aplikasi eksternal.
 */
public class KanaAudioEngine {
    private static final KanaAudioEngine INSTANCE = new KanaAudioEngine();
    private static final HttpClient HTTP = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(10))
            .followRedirects(HttpClient.Redirect.NORMAL)
            .build();

    private final YTMusicService ytService = new YTMusicService();
    private final List<TrackInfo> queue = new CopyOnWriteArrayList<>();
    private final AtomicInteger generation = new AtomicInteger(0);

    private int queueIndex = -1;
    private volatile boolean playing = false;
    private volatile boolean paused = false;
    private volatile String status = "Siap memutar";
    private int alSource = 0;

    public static KanaAudioEngine get() {
        return INSTANCE;
    }

    public void setQueueAndPlay(List<TrackInfo> tracks, int startIndex) {
        queue.clear();
        queue.addAll(tracks);
        playIndex(startIndex);
    }

    public void playSingle(TrackInfo track) {
        queue.clear();
        queue.add(track);
        playIndex(0);
    }

    public void playIndex(int index) {
        if (index < 0 || index >= queue.size()) return;
        this.queueIndex = index;
        TrackInfo track = queue.get(index);
        int gen = generation.incrementAndGet();
        this.paused = false;
        this.playing = true;
        this.status = "Memuat stream: " + track.title();

        Thread worker = new Thread(() -> streamTrackWorker(track, gen), "KanaMeira-AudioWorker");
        worker.setDaemon(true);
        worker.start();
    }

    private void streamTrackWorker(TrackInfo track, int gen) {
        try {
            String streamUrl = ytService.resolvePlayableStream(track).join();
            if (gen != generation.get()) return;

            if (streamUrl == null || streamUrl.isBlank()) {
                this.status = "Stream tidak tersedia untuk lagu ini";
                this.playing = false;
                return;
            }

            HttpRequest req = HttpRequest.newBuilder()
                    .uri(URI.create(streamUrl))
                    .header("User-Agent", "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36")
                    .GET()
                    .build();

            HttpResponse<InputStream> response = HTTP.send(req, HttpResponse.BodyHandlers.ofInputStream());
            if (gen != generation.get()) return;

            try (InputStream rawIn = new BufferedInputStream(response.body(), 32768)) {
                Bitstream bitstream = new Bitstream(rawIn);
                Decoder decoder = new Decoder();

                int source = ensureSource();
                if (source == 0) {
                    this.status = "OpenAL belum siap";
                    this.playing = false;
                    return;
                }

                AL10.alSourceStop(source);
                clearProcessedBuffers(source);
                AL10.alSourcef(source, AL10.AL_GAIN, KanaMeiraConfig.get().volume);

                this.status = "Memutar: " + track.title();
                List<Integer> activeBuffers = new ArrayList<>();

                while (gen == generation.get()) {
                    if (paused) {
                        if (AL10.alGetSourcei(source, AL10.AL_SOURCE_STATE) == AL10.AL_PLAYING) {
                            AL10.alSourcePause(source);
                        }
                        Thread.sleep(60);
                        continue;
                    }

                    // Reclaim processed OpenAL buffers
                    int processed = AL10.alGetSourcei(source, AL10.AL_BUFFERS_PROCESSED);
                    while (processed-- > 0) {
                        int buf = AL10.alSourceUnqueueBuffers(source);
                        AL10.alDeleteBuffers(buf);
                        activeBuffers.remove(Integer.valueOf(buf));
                    }

                    // Keep max ~16 buffers queued to keep RAM usage ultra-low on mobile
                    if (activeBuffers.size() >= 16) {
                        if (AL10.alGetSourcei(source, AL10.AL_SOURCE_STATE) != AL10.AL_PLAYING) {
                            AL10.alSourcePlay(source);
                        }
                        Thread.sleep(25);
                        continue;
                    }

                    Header frameHeader = bitstream.readFrame();
                    if (frameHeader == null) {
                        break; // End of stream
                    }

                    SampleBuffer output = (SampleBuffer) decoder.decodeFrame(frameHeader, bitstream);
                    short[] samples = output.getBuffer();
                    int len = output.getBufferLength();
                    int channels = output.getChannelCount();
                    int sampleRate = output.getSampleFrequency();

                    ByteBuffer pcm = BufferUtils.createByteBuffer(len * 2);
                    for (int i = 0; i < len; i++) {
                        pcm.putShort(samples[i]);
                    }
                    pcm.flip();

                    int alBuf = AL10.alGenBuffers();
                    int format = (channels == 1) ? AL10.AL_FORMAT_MONO16 : AL10.AL_FORMAT_STEREO16;
                    AL10.alBufferData(alBuf, format, pcm, sampleRate);
                    AL10.alSourceQueueBuffers(source, alBuf);
                    activeBuffers.add(alBuf);

                    if (AL10.alGetSourcei(source, AL10.AL_SOURCE_STATE) != AL10.AL_PLAYING) {
                        AL10.alSourcePlay(source);
                    }

                    bitstream.closeFrame();
                }

                // Wait for remaining queued audio to finish if not skipped
                while (gen == generation.get() && AL10.alGetSourcei(source, AL10.AL_SOURCE_STATE) == AL10.AL_PLAYING) {
                    Thread.sleep(80);
                }
                clearProcessedBuffers(source);

                if (gen == generation.get() && queueIndex + 1 < queue.size()) {
                    playIndex(queueIndex + 1);
                } else if (gen == generation.get()) {
                    this.playing = false;
                    this.status = "Selesai";
                }
            }
        } catch (Exception e) {
            if (gen == generation.get()) {
                this.playing = false;
                this.status = "Gagal memutar stream";
            }
        }
    }

    private synchronized int ensureSource() {
        try {
            if (alSource == 0 || !AL10.alIsSource(alSource)) {
                alSource = AL10.alGenSources();
            }
            return alSource;
        } catch (Throwable t) {
            return 0;
        }
    }

    private void clearProcessedBuffers(int source) {
        try {
            int queued = AL10.alGetSourcei(source, AL10.AL_BUFFERS_QUEUED);
            while (queued-- > 0) {
                int buf = AL10.alSourceUnqueueBuffers(source);
                AL10.alDeleteBuffers(buf);
            }
        } catch (Throwable ignored) {
        }
    }

    public void togglePause() {
        if (!playing) return;
        this.paused = !this.paused;
        try {
            int source = ensureSource();
            if (source != 0) {
                if (this.paused) AL10.alSourcePause(source);
                else AL10.alSourcePlay(source);
            }
        } catch (Throwable ignored) {
        }
    }

    public void next() {
        if (queueIndex + 1 < queue.size()) {
            playIndex(queueIndex + 1);
        }
    }

    public void prev() {
        if (queueIndex - 1 >= 0) {
            playIndex(queueIndex - 1);
        }
    }

    public void setVolume(float vol) {
        float clamped = Math.max(0f, Math.min(1f, vol));
        KanaMeiraConfig cfg = KanaMeiraConfig.get();
        cfg.volume = clamped;
        cfg.save();
        try {
            int source = ensureSource();
            if (source != 0) {
                AL10.alSourcef(source, AL10.AL_GAIN, clamped);
            }
        } catch (Throwable ignored) {
        }
    }

    public void shutdown() {
        generation.incrementAndGet();
        playing = false;
        try {
            if (alSource != 0 && AL10.alIsSource(alSource)) {
                AL10.alSourceStop(alSource);
                clearProcessedBuffers(alSource);
                AL10.alDeleteSources(alSource);
            }
        } catch (Throwable ignored) {
        }
    }

    public boolean isPlaying() {
        return playing && !paused;
    }

    public boolean isPaused() {
        return paused;
    }

    public String getStatus() {
        return status;
    }

    public String getCurrentTitle() {
        if (queueIndex >= 0 && queueIndex < queue.size()) {
            return queue.get(queueIndex).title();
        }
        return "Tidak ada lagu aktif";
    }
}
