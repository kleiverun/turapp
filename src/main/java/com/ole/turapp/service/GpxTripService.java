package com.ole.turapp.service;

import com.ole.turapp.dto.GpxTripImportResponse;
import com.ole.turapp.dto.TripResponse;
import com.ole.turapp.exception.TripAlreadyImportedException;
import com.ole.turapp.service.FitActivityParser.ParsedActivity;
import com.ole.turapp.service.GpxTrackParser.ParsedTrack;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.io.InputStream;
import java.time.ZoneId;
import java.util.Locale;

/**
 * Imports a recorded GPX track (e.g. exported from Strava, a watch or another app)
 * as a finished trip with its track points.
 *
 * <p>A file whose start time matches one of the user's existing trips is rejected
 * with 409, so the same file (or the same activity already imported from Garmin)
 * is not imported twice.
 */
@Service
public class GpxTripService {

    private static final ZoneId NAME_ZONE = ZoneId.of("Europe/Oslo");
    private static final int MAX_NAME_LENGTH = 255;

    private final GpxTrackParser gpxTrackParser;
    private final TripService tripService;

    public GpxTripService(GpxTrackParser gpxTrackParser, TripService tripService) {
        this.gpxTrackParser = gpxTrackParser;
        this.tripService = tripService;
    }

    public GpxTripImportResponse importGpx(Long userId, InputStream gpx) {
        ParsedTrack track = parse(gpx);
        ParsedActivity activity = track.activity();

        if (tripService.hasTripStartingAt(userId, activity.startedAt())) {
            throw new TripAlreadyImportedException(
                    "A trip starting at " + activity.startedAt() + " already exists");
        }

        TripResponse trip = tripService.importTrip(userId, tripName(track), activity, null);
        return new GpxTripImportResponse(activity.points().size(), trip);
    }

    private ParsedTrack parse(InputStream gpx) {
        try (InputStream in = gpx) {
            return gpxTrackParser.parse(in);
        } catch (IOException e) {
            throw new IllegalArgumentException("Could not read the GPX file: " + e.getMessage(), e);
        }
    }

    /** The track's own name, else e.g. "Hiking 2026-09-19", else "GPX activity 2026-09-19". */
    String tripName(ParsedTrack track) {
        if (track.name() != null) {
            return track.name().length() > MAX_NAME_LENGTH
                    ? track.name().substring(0, MAX_NAME_LENGTH)
                    : track.name();
        }
        String sport = track.activity().sport();
        String prefix = sport == null || sport.isBlank()
                ? "GPX activity"
                : capitalize(sport.replace('_', ' ').toLowerCase(Locale.ROOT));
        return prefix + " " + track.activity().startedAt().atZone(NAME_ZONE).toLocalDate();
    }

    private String capitalize(String text) {
        return Character.toUpperCase(text.charAt(0)) + text.substring(1);
    }
}
