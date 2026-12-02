package com.ole.turapp.service;

import com.ole.turapp.service.FitActivityParser.ParsedActivity;
import com.ole.turapp.service.FitActivityParser.ParsedPoint;
import com.ole.turapp.service.GpxTrackParser.ParsedTrack;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

class GpxTrackParserTest {

    private final GpxTrackParser parser = new GpxTrackParser();

    private InputStream gpx(String xml) {
        return new ByteArrayInputStream(xml.getBytes(StandardCharsets.UTF_8));
    }

    @Test
    void parse_Track_ReturnsNameSportPointsAndSummary() {
        String xml = """
                <?xml version="1.0" encoding="UTF-8"?>
                <gpx version="1.1" creator="test" xmlns="http://www.topografix.com/GPX/1/1">
                  <trk>
                    <name>Morning hike</name>
                    <type>hiking</type>
                    <trkseg>
                      <trkpt lat="60.0" lon="9.0"><ele>650.5</ele><time>2026-09-19T08:00:00Z</time></trkpt>
                      <trkpt lat="60.01" lon="9.0"><ele>700</ele><time>2026-09-19T08:30:00Z</time></trkpt>
                      <trkpt lat="60.02" lon="9.0"><time>2026-09-19T09:00:00.500Z</time></trkpt>
                    </trkseg>
                  </trk>
                </gpx>
                """;

        ParsedTrack track = parser.parse(gpx(xml));
        ParsedActivity activity = track.activity();

        assertThat(track.name()).isEqualTo("Morning hike");
        assertThat(activity.sport()).isEqualTo("hiking");
        assertThat(activity.points()).hasSize(3);
        assertThat(activity.points().get(0))
                .isEqualTo(new ParsedPoint(60.0, 9.0, 650.5, Instant.parse("2026-09-19T08:00:00Z")));
        assertThat(activity.points().get(2).altitude()).isNull();
        assertThat(activity.startedAt()).isEqualTo(Instant.parse("2026-09-19T08:00:00Z"));
        assertThat(activity.endedAt()).isEqualTo(Instant.parse("2026-09-19T09:00:00.500Z"));
        assertThat(activity.durationSeconds()).isEqualTo(3600);
        // 0.02 degrees of latitude is about 2224 m.
        assertThat(activity.distanceMeters()).isCloseTo(2224, within(5.0));
    }

    @Test
    void parse_SeveralSegments_DoesNotCountGapBetweenSegments() {
        String xml = """
                <gpx>
                  <trk>
                    <trkseg>
                      <trkpt lat="60.0" lon="9.0"><time>2026-09-19T08:00:00Z</time></trkpt>
                      <trkpt lat="60.01" lon="9.0"><time>2026-09-19T08:10:00Z</time></trkpt>
                    </trkseg>
                    <trkseg>
                      <trkpt lat="61.0" lon="9.0"><time>2026-09-19T09:00:00Z</time></trkpt>
                      <trkpt lat="61.01" lon="9.0"><time>2026-09-19T09:10:00Z</time></trkpt>
                    </trkseg>
                  </trk>
                </gpx>
                """;

        ParsedActivity activity = parser.parse(gpx(xml)).activity();

        assertThat(activity.points()).hasSize(4);
        assertThat(activity.distanceMeters()).isCloseTo(2224, within(5.0));
        assertThat(activity.durationSeconds()).isEqualTo(70 * 60);
    }

    @Test
    void parse_NoTrackName_FallsBackToMetadataName() {
        String xml = """
                <gpx>
                  <metadata><name>From metadata</name></metadata>
                  <trk><trkseg>
                    <trkpt lat="60.0" lon="9.0"><time>2026-09-19T08:00:00Z</time></trkpt>
                  </trkseg></trk>
                </gpx>
                """;

        assertThat(parser.parse(gpx(xml)).name()).isEqualTo("From metadata");
    }

    @Test
    void parse_PointsWithoutTime_AreSkipped() {
        String xml = """
                <gpx><trk><trkseg>
                  <trkpt lat="60.0" lon="9.0"></trkpt>
                  <trkpt lat="60.01" lon="9.0"><time>2026-09-19T08:00:00Z</time></trkpt>
                </trkseg></trk></gpx>
                """;

        ParsedTrack track = parser.parse(gpx(xml));

        assertThat(track.name()).isNull();
        assertThat(track.activity().points()).hasSize(1);
        assertThat(track.activity().startedAt()).isEqualTo(Instant.parse("2026-09-19T08:00:00Z"));
    }

    @Test
    void parseTime_OffsetAndNoZone_AreConvertedToUtc() {
        assertThat(parser.parseTime("2026-09-19T10:00:00+02:00"))
                .isEqualTo(Instant.parse("2026-09-19T08:00:00Z"));
        assertThat(parser.parseTime("2026-09-19T08:00:00"))
                .isEqualTo(Instant.parse("2026-09-19T08:00:00Z"));
    }

    @Test
    void parse_NoTimestamps_Throws() {
        String xml = """
                <gpx><trk><trkseg>
                  <trkpt lat="60.0" lon="9.0"></trkpt>
                </trkseg></trk></gpx>
                """;

        assertThatThrownBy(() -> parser.parse(gpx(xml)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("no timestamps");
    }

    @Test
    void parse_OnlyRoutes_ThrowsNoTrackPoints() {
        String xml = """
                <gpx><rte><rtept lat="60.0" lon="9.0"/></rte></gpx>
                """;

        assertThatThrownBy(() -> parser.parse(gpx(xml)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("no track points");
    }

    @Test
    void parse_InvalidLatitude_Throws() {
        String xml = """
                <gpx><trk><trkseg>
                  <trkpt lat="95.0" lon="9.0"><time>2026-09-19T08:00:00Z</time></trkpt>
                </trkseg></trk></gpx>
                """;

        assertThatThrownBy(() -> parser.parse(gpx(xml)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("lat");
    }

    @Test
    void parse_InvalidTime_Throws() {
        String xml = """
                <gpx><trk><trkseg>
                  <trkpt lat="60.0" lon="9.0"><time>yesterday</time></trkpt>
                </trkseg></trk></gpx>
                """;

        assertThatThrownBy(() -> parser.parse(gpx(xml)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("time");
    }

    @Test
    void parse_Doctype_IsRejected() {
        String xml = """
                <?xml version="1.0"?>
                <!DOCTYPE gpx [<!ENTITY xxe SYSTEM "file:///etc/passwd">]>
                <gpx><trk><name>&xxe;</name></trk></gpx>
                """;

        assertThatThrownBy(() -> parser.parse(gpx(xml)))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
