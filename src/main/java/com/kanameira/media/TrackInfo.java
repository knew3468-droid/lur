package com.kanameira.media;

public record TrackInfo(
        String id,
        String title,
        String artist,
        String duration,
        String source,
        String directAudioUrl
) {
    public TrackInfo(String id, String title, String artist, String duration, String source) {
        this(id, title, artist, duration, source, null);
    }
}
