package gg.moonflower.etched.neoforge;

import com.mojang.serialization.Codec;
import gg.moonflower.etched.api.record.TrackData;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

/** In 4.x a single entry is both track and title; a longer list starts with the album header. */
public record DiscRecording(List<TrackData> entries) {
    public static final Codec<DiscRecording> CODEC = TrackData.CODEC.listOf()
            .xmap(DiscRecording::new, DiscRecording::entries);

    public DiscRecording {
        entries = List.copyOf(entries);
    }

    public Optional<TrackData> album() {
        return entries.stream().findFirst().filter(entry -> TrackData.isValidURL(entry.url()));
    }

    public boolean hasAlbumHeader() {
        return entries.size() > 1;
    }

    private Stream<TrackData> trackEntries() {
        return entries.stream().skip(hasAlbumHeader() ? 1 : 0);
    }

    public List<TrackData> tracks() {
        return trackEntries().filter(entry -> TrackData.isValidURL(entry.url())).toList();
    }

    public Stream<TrackData> localTracks() {
        return trackEntries().filter(entry -> TrackData.localSoundId(entry.url()) != null);
    }
}
