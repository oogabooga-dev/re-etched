package gg.moonflower.etched.client.radio.source;

import gg.moonflower.etched.client.radio.RadioFailure;
import gg.moonflower.etched.common.radio.RadioUrlValidator;
import java.net.URI;

/** Permanent page and label stored for a provider track or album header. */
public record DiscTrackMetadata(URI page, String artist, String title) {
    static DiscTrackMetadata checked(URI page, String artist, String title, RadioResolveContext context)
            throws RadioSourceException {
        if (!RadioUrlValidator.validate(page.toString()).valid()
                || artist.length() > context.limits().maxLineLength() || title.length() > context.limits().maxLineLength()) {
            throw new RadioSourceException(RadioFailure.Code.RESOURCE_LIMIT, false, "Invalid or oversized disc metadata", null);
        }
        return new DiscTrackMetadata(page, artist, title);
    }
}
