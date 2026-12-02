package com.ole.turapp.service;

import com.ole.turapp.service.FitActivityParser.ParsedActivity;
import com.ole.turapp.service.FitActivityParser.ParsedPoint;
import org.springframework.stereotype.Component;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;

import java.io.InputStream;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.temporal.TemporalAccessor;
import java.util.ArrayList;
import java.util.List;

/**
 * Parses the recorded tracks ({@code <trk>}) of a GPX file into one activity.
 *
 * <p>All {@code <trkpt>} elements of all tracks and segments become the points of
 * a single activity, in file order. Points without a {@code <time>} are skipped,
 * since every saved track point needs a timestamp; a file with no timestamps at
 * all (typically a planned route exported as a track) is rejected. Distance is
 * summed per segment, so the gap between two segments (e.g. a pause with the GPS
 * off) is not counted.
 *
 * <p>The XML is read with the same XXE-hardened parser as {@link GpxRouteParser}.
 */
@Component
public class GpxTrackParser {

    /** One parsed GPX track: the activity plus the name from the file, if any. */
    public record ParsedTrack(String name, ParsedActivity activity) {}

    /**
     * Reads every track point in the given GPX stream as one activity.
     *
     * @throws IllegalArgumentException if the stream is not GPX, has no track points
     *                                  or has no timestamps
     */
    public ParsedTrack parse(InputStream gpx) {
        Document document = GpxRouteParser.parseDocument(gpx);

        NodeList tracks = document.getElementsByTagName("trk");
        String name = null;
        String sport = null;
        List<ParsedPoint> points = new ArrayList<>();
        double distanceMeters = 0;
        int pointsInFile = 0;

        for (int t = 0; t < tracks.getLength(); t++) {
            Element trk = (Element) tracks.item(t);
            if (name == null) name = firstChildText(trk, "name");
            if (sport == null) sport = firstChildText(trk, "type");

            for (Element segment : childElements(trk, "trkseg")) {
                List<ParsedPoint> segmentPoints = new ArrayList<>();
                for (Element trkpt : childElements(segment, "trkpt")) {
                    pointsInFile++;
                    ParsedPoint point = toPoint(trkpt);
                    if (point != null) segmentPoints.add(point);
                }
                distanceMeters += FitActivityParser.pathLength(segmentPoints);
                points.addAll(segmentPoints);
            }
        }

        if (pointsInFile == 0) {
            throw new IllegalArgumentException("The GPX file contains no track points (<trkpt>)");
        }
        if (points.isEmpty()) {
            throw new IllegalArgumentException(
                    "The GPX track has no timestamps (<time>), so it cannot be imported as a trip");
        }
        if (name == null) {
            name = metadataName(document);
        }

        Instant startedAt = points.get(0).timestamp();
        Instant endedAt = points.get(points.size() - 1).timestamp();
        long durationSeconds = Math.max(0, Duration.between(startedAt, endedAt).getSeconds());
        return new ParsedTrack(name,
                new ParsedActivity(sport, startedAt, endedAt, durationSeconds, distanceMeters, points));
    }

    /** A point with coordinates, optional elevation and time; {@code null} if it has no time. */
    private ParsedPoint toPoint(Element trkpt) {
        String time = firstChildText(trkpt, "time");
        if (time == null) {
            return null;
        }
        double lat = parseCoord(trkpt.getAttribute("lat"), "lat", -90, 90);
        double lon = parseCoord(trkpt.getAttribute("lon"), "lon", -180, 180);
        return new ParsedPoint(lat, lon, parseElevation(firstChildText(trkpt, "ele")), parseTime(time));
    }

    private double parseCoord(String value, String attr, double min, double max) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("Track point is missing required attribute '" + attr + "'");
        }
        double parsed;
        try {
            parsed = Double.parseDouble(value.trim());
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("Invalid " + attr + " value in track point: '" + value + "'");
        }
        if (parsed < min || parsed > max) {
            throw new IllegalArgumentException("Invalid " + attr + " value in track point: '" + value + "'");
        }
        return parsed;
    }

    /** Elevation is optional; an unreadable value is treated as missing rather than failing the import. */
    private Double parseElevation(String value) {
        if (value == null) {
            return null;
        }
        try {
            return Double.parseDouble(value);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /** ISO 8601 with "Z" or an offset; a time without zone is taken as UTC (as GPX prescribes). */
    Instant parseTime(String value) {
        try {
            TemporalAccessor parsed = DateTimeFormatter.ISO_DATE_TIME.parseBest(
                    value, OffsetDateTime::from, LocalDateTime::from);
            if (parsed instanceof OffsetDateTime offset) {
                return offset.toInstant();
            }
            return ((LocalDateTime) parsed).toInstant(ZoneOffset.UTC);
        } catch (DateTimeParseException e) {
            throw new IllegalArgumentException("Invalid time value in track point: '" + value + "'");
        }
    }

    private String metadataName(Document document) {
        NodeList metadata = document.getElementsByTagName("metadata");
        return metadata.getLength() > 0 ? firstChildText((Element) metadata.item(0), "name") : null;
    }

    private List<Element> childElements(Element parent, String tagName) {
        List<Element> result = new ArrayList<>();
        NodeList children = parent.getChildNodes();
        for (int i = 0; i < children.getLength(); i++) {
            Node child = children.item(i);
            if (child.getNodeType() == Node.ELEMENT_NODE && tagName.equals(child.getNodeName())) {
                result.add((Element) child);
            }
        }
        return result;
    }

    /** Trimmed text of the first direct child element with the given tag name, or {@code null}. */
    private String firstChildText(Element parent, String tagName) {
        List<Element> matches = childElements(parent, tagName);
        if (matches.isEmpty()) {
            return null;
        }
        String text = matches.get(0).getTextContent();
        return text == null || text.isBlank() ? null : text.trim();
    }
}
