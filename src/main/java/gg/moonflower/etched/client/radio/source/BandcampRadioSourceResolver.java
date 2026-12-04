package gg.moonflower.etched.client.radio.source;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import gg.moonflower.etched.client.radio.RadioFailure;
import gg.moonflower.etched.client.radio.net.RadioHttpRequest;
import gg.moonflower.etched.client.radio.net.RadioHttpResponse;
import gg.moonflower.etched.client.radio.net.RadioTransportException;
import org.apache.commons.lang3.StringEscapeUtils;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Resolves Bandcamp track and album pages into finite radio programs. */
public final class BandcampRadioSourceResolver implements RadioSourceProgramResolver {

    private static final Pattern TRALBUM_DATA = Pattern.compile(
            "(?is)\\bdata-tralbum\\s*=\\s*([\"'])(.*?)\\1");

    private final DirectRadioSourceResolver direct;

    public BandcampRadioSourceResolver() {
        this(new DirectRadioSourceResolver());
    }

    BandcampRadioSourceResolver(DirectRadioSourceResolver direct) {
        this.direct = Objects.requireNonNull(direct, "direct");
    }

    @Override
    public boolean supports(URI input) {
        return supportsPage(input);
    }

    public static boolean supportsPage(URI input) {
        if (input == null || !input.isAbsolute() || input.getRawUserInfo() != null) {
            return false;
        }
        String scheme = input.getScheme();
        String host = input.getHost();
        if (scheme == null || host == null
                || !scheme.equalsIgnoreCase("http") && !scheme.equalsIgnoreCase("https")) {
            return false;
        }
        String normalizedHost = host.toLowerCase(Locale.ROOT);
        return normalizedHost.equals("bandcamp.com") || normalizedHost.endsWith(".bandcamp.com");
    }

    @Override
    public RadioSourceProgram resolveProgram(URI input, RadioResolveContext context)
            throws RadioSourceException {
        ParsedPage page = this.fetchPage(input, context);
        List<RadioSourceProgram.Track> descriptors = new ArrayList<>(page.tracks().size());
        for (ParsedTrack track : page.tracks()) {
            descriptors.add(new RadioSourceProgram.Track(track.source(), track.title(),
                    next -> this.openTrack(input, track, next)));
        }
        return new RadioSourceProgram(RadioSourceProgram.Kind.SERVICE_TRACKS, input, descriptors);
    }

    private RadioResolvedSource openTrack(URI servicePage, ParsedTrack track,
                                          RadioResolveContext context) throws RadioSourceException {
        context.cancellation().throwIfCancelled();
        try {
            return this.direct.resolve(track.media(), context);
        } catch (RadioSourceException exception) {
            if (!isExpiredMediaStatus(exception)) {
                throw exception;
            }
        }

        ParsedPage refreshed = this.fetchPage(servicePage, context);
        ParsedTrack refreshedTrack = refreshed.tracks().stream()
                .filter(candidate -> track.identity() != null
                        ? track.identity().equals(candidate.identity())
                        : candidate.index() == track.index())
                .findFirst()
                .orElseThrow(() -> failure(RadioFailure.Code.UNSUPPORTED_AUDIO,
                        "The refreshed Bandcamp page no longer contains this playable track", null));
        return this.direct.resolve(refreshedTrack.media(), context);
    }

    private ParsedPage fetchPage(URI servicePage, RadioResolveContext context)
            throws RadioSourceException {
        PageData page = fetchPageData(servicePage, context);
        return parsePage(page.uri(), page.root(), context);
    }

    public java.util.Optional<URI> discArtwork(URI input, RadioResolveContext context) throws RadioSourceException {
        JsonObject page = fetchPageData(input, context).root();
        var current = page.get("current");
        if (current == null || !current.isJsonObject()) return java.util.Optional.empty();
        var id = current.getAsJsonObject().get("art_id");
        if (id == null || !id.isJsonPrimitive() || !id.getAsString().matches("[0-9]{1,20}")) return java.util.Optional.empty();
        return java.util.Optional.of(URI.create("https://f4.bcbits.com/img/a" + id.getAsString() + "_1.jpg"));
    }

    /** The first entry describes the input page. Album tracks follow it in the order printed on the page. */
    public List<DiscTrackMetadata> readDiscMetadata(URI input, RadioResolveContext context) throws RadioSourceException {
        PageData page = fetchPageData(input, context);
        JsonObject root = page.root();
        try {
            JsonObject current = requiredObject(root, "current");
            String type = requiredString(current, "type");
            String artist = StringEscapeUtils.unescapeHtml4(requiredString(root, "artist"));
            var header = DiscTrackMetadata.checked(input, artist,
                    StringEscapeUtils.unescapeHtml4(requiredString(current, "title")), context);
            if ("track".equals(type)) return List.of(header);
            JsonArray tracks = root.getAsJsonArray("trackinfo");
            if (!"album".equals(type) || tracks == null || tracks.size() == 0) {
                throw new JsonParseException("Expected a track or a nonempty album");
            }
            context.budget().consumeEntries(tracks.size());
            var entries = new ArrayList<DiscTrackMetadata>(tracks.size() + 1);
            entries.add(header);
            for (var element : tracks) {
                var track = element.getAsJsonObject();
                String credited = optionalString(track, "artist");
                entries.add(DiscTrackMetadata.checked(bandcampTrackUri(page.uri(), requiredString(track, "title_link")),
                        credited == null ? artist : StringEscapeUtils.unescapeHtml4(credited),
                        StringEscapeUtils.unescapeHtml4(requiredString(track, "title")), context));
            }
            return List.copyOf(entries);
        } catch (JsonParseException | IllegalStateException | IllegalArgumentException | ClassCastException | UnsupportedOperationException exception) {
            throw failure(RadioFailure.Code.UNSUPPORTED_AUDIO, "Bandcamp disc metadata is invalid", exception);
        }
    }

    private record PageData(URI uri, JsonObject root) {}

    private PageData fetchPageData(URI input, RadioResolveContext context) throws RadioSourceException {
        Objects.requireNonNull(input, "input");
        Objects.requireNonNull(context, "context");
        if (!this.supports(input)) {
            throw failure(RadioFailure.Code.INVALID_URL,
                    "Bandcamp sources must use an HTTP(S) bandcamp.com URL without user info", null);
        }

        context.cancellation().throwIfCancelled();
        context.budget().consumeSteps(1);
        RadioHttpRequest request = RadioHttpRequest.resource(input)
                .withMaxRedirects(context.budget().remainingSteps());
        RadioHttpResponse response;
        try {
            response = context.transport().execute(request, context.cancellation());
        } catch (RadioTransportException exception) {
            context.budget().consumeSteps(exception.redirectCount());
            if (exception.code() == RadioFailure.Code.TOO_MANY_REDIRECTS
                    && context.budget().remainingSteps() == 0) {
                throw failure(RadioFailure.Code.RESOURCE_LIMIT,
                        "Bandcamp resolution exceeded the configured step limit", exception);
            }
            throw RadioSourceException.fromTransport(exception);
        }

        try (response) {
            context.budget().consumeSteps(response.redirectCount());
            if (!this.supports(response.uri())) {
                throw failure(RadioFailure.Code.INVALID_URL,
                        "Bandcamp redirected the service page outside bandcamp.com", null);
            }
            RadioHttpStatus.requireSuccess(response, "Bandcamp");
            String html = readHtml(response, context);
            return new PageData(response.uri(), pageJson(html));
        }
    }

    private static String readHtml(RadioHttpResponse response, RadioResolveContext context)
            throws RadioSourceException {
        int limit = context.limits().maxPlaylistBytes();
        ByteArrayOutputStream body = new ByteArrayOutputStream(Math.min(limit, 8192));
        byte[] buffer = new byte[(int) Math.min((long) limit + 1, 8192L)];
        try {
            while (body.size() <= limit) {
                context.cancellation().throwIfCancelled();
                int remaining = (int) Math.min((long) buffer.length, (long) limit + 1 - body.size());
                int read = response.body().read(buffer, 0, remaining);
                if (read < 0) {
                    return body.toString(StandardCharsets.UTF_8);
                }
                if (read > 0) {
                    body.write(buffer, 0, read);
                    String html = body.toString(StandardCharsets.UTF_8);
                    if (TRALBUM_DATA.matcher(html).find()) {
                        return html;
                    }
                }
            }
        } catch (RadioTransportException exception) {
            throw RadioSourceException.fromTransport(exception);
        } catch (IOException exception) {
            throw failure(RadioFailure.Code.UNKNOWN, "Could not read the Bandcamp page", exception);
        }
        throw failure(RadioFailure.Code.PLAYLIST_TOO_LARGE,
                "Bandcamp page exceeds the configured body limit", null);
    }

    private static JsonObject pageJson(String html) throws RadioSourceException {
        Matcher matcher = TRALBUM_DATA.matcher(html);
        if (!matcher.find()) {
            throw failure(RadioFailure.Code.UNSUPPORTED_AUDIO,
                    "Bandcamp page does not contain track data", null);
        }

        try {
            String rawJson = StringEscapeUtils.unescapeHtml4(matcher.group(2));
            return JsonParser.parseString(rawJson).getAsJsonObject();
        } catch (JsonParseException | IllegalStateException exception) {
            throw failure(RadioFailure.Code.UNSUPPORTED_AUDIO, "Bandcamp page contains invalid track data", exception);
        }
    }

    private static ParsedPage parsePage(URI pageUri, JsonObject root, RadioResolveContext context)
            throws RadioSourceException {
        try {
            JsonObject current = requiredObject(root, "current");
            String type = requiredString(current, "type");
            if (!type.equals("track") && !type.equals("album")) {
                throw new JsonParseException("current.type is not track or album");
            }

            JsonArray trackInfo = root.getAsJsonArray("trackinfo");
            if (trackInfo == null) {
                throw new JsonParseException("trackinfo is missing");
            }
            context.budget().consumeEntries(trackInfo.size());
            List<ParsedTrack> tracks = new ArrayList<>(trackInfo.size());
            for (int i = 0; i < trackInfo.size(); i++) {
                JsonObject entry = trackInfo.get(i).getAsJsonObject();
                JsonObject files = entry.getAsJsonObject("file");
                String mediaValue = optionalString(files, "mp3-128");
                if (mediaValue == null) {
                    continue;
                }
                URI media = absoluteHttpUri(mediaValue, "Bandcamp mp3-128 URL");
                URI source = type.equals("album")
                        ? bandcampTrackUri(pageUri, requiredString(entry, "title_link")) : pageUri;
                tracks.add(new ParsedTrack(i, trackIdentity(entry), source,
                        optionalString(entry, "title"), media));
            }
            if (tracks.isEmpty()) {
                throw new JsonParseException("trackinfo contains no mp3-128 files");
            }
            return new ParsedPage(List.copyOf(tracks));
        } catch (JsonParseException | IllegalStateException | IllegalArgumentException exception) {
            throw failure(RadioFailure.Code.UNSUPPORTED_AUDIO,
                    "Bandcamp page contains invalid track data", exception);
        }
    }

    private static URI bandcampTrackUri(URI pageUri, String value) {
        URI track = pageUri.resolve(value);
        if (track.getRawUserInfo() != null || track.getHost() == null) {
            throw new IllegalArgumentException("Bandcamp track URL is invalid");
        }
        String scheme = track.getScheme();
        String host = track.getHost().toLowerCase(Locale.ROOT);
        if (scheme == null || !scheme.equalsIgnoreCase("http") && !scheme.equalsIgnoreCase("https")
                || !host.equals("bandcamp.com") && !host.endsWith(".bandcamp.com")) {
            throw new IllegalArgumentException("Bandcamp track URL leaves bandcamp.com");
        }
        return track;
    }

    private static URI absoluteHttpUri(String value, String description) {
        URI uri = URI.create(value);
        String scheme = uri.getScheme();
        if (!uri.isAbsolute() || uri.getHost() == null || uri.getRawUserInfo() != null
                || scheme == null || !scheme.equalsIgnoreCase("http") && !scheme.equalsIgnoreCase("https")) {
            throw new IllegalArgumentException(description + " is invalid");
        }
        return uri;
    }

    private static JsonObject requiredObject(JsonObject object, String name) {
        JsonObject value = object.getAsJsonObject(name);
        if (value == null) {
            throw new JsonParseException(name + " is missing");
        }
        return value;
    }

    private static String requiredString(JsonObject object, String name) {
        String value = optionalString(object, name);
        if (value == null) {
            throw new JsonParseException(name + " is missing");
        }
        return value;
    }

    private static String optionalString(JsonObject object, String name) {
        if (object == null) {
            return null;
        }
        JsonElement value = object.get(name);
        return value == null || value.isJsonNull() ? null : value.getAsString();
    }

    private static String trackIdentity(JsonObject track) {
        String identity = optionalString(track, "track_id");
        return identity != null ? identity : optionalString(track, "id");
    }

    private static boolean isExpiredMediaStatus(RadioSourceException exception) {
        return exception.code() == RadioFailure.Code.HTTP_STATUS
                && (exception.httpStatus() == 401 || exception.httpStatus() == 403
                || exception.httpStatus() == 404);
    }

    private static RadioSourceException failure(RadioFailure.Code code, String message,
                                                Throwable cause) {
        return new RadioSourceException(code, false, message, cause);
    }

    private record ParsedPage(List<ParsedTrack> tracks) {
    }

    private record ParsedTrack(int index, String identity, URI source, String title, URI media) {
    }
}
