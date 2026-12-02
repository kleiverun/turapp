package com.ole.turapp.service;

import com.ole.turapp.dto.GpxTripImportResponse;
import com.ole.turapp.dto.TripResponse;
import com.ole.turapp.exception.TripAlreadyImportedException;
import com.ole.turapp.service.FitActivityParser.ParsedActivity;
import com.ole.turapp.service.FitActivityParser.ParsedPoint;
import com.ole.turapp.service.GpxTrackParser.ParsedTrack;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class GpxTripServiceTest {

    private static final Long USER_ID = 1L;
    private static final Instant START = Instant.parse("2026-09-19T22:30:00Z");

    @Mock
    private GpxTrackParser gpxTrackParser;

    @Mock
    private TripService tripService;

    private GpxTripService service;

    @BeforeEach
    void setUp() {
        service = new GpxTripService(gpxTrackParser, tripService);
    }

    private ParsedTrack track(String name, String sport) {
        List<ParsedPoint> points = List.of(
                new ParsedPoint(60.0, 9.3, 650.0, START),
                new ParsedPoint(60.1, 9.4, 700.0, START.plusSeconds(60)));
        return new ParsedTrack(name, new ParsedActivity(sport, START, START.plusSeconds(60), 60, 1200.0, points));
    }

    private InputStream file() {
        return new ByteArrayInputStream("<gpx/>".getBytes());
    }

    @Test
    void importGpx_NewTrack_SavesTripWithTrackName() {
        ParsedTrack parsed = track("Evening run", "running");
        TripResponse trip = new TripResponse(7L, "Evening run", null, 1200.0, 60L, "PRIVATE",
                START, START.plusSeconds(60));
        when(gpxTrackParser.parse(any())).thenReturn(parsed);
        when(tripService.hasTripStartingAt(USER_ID, START)).thenReturn(false);
        when(tripService.importTrip(eq(USER_ID), eq("Evening run"), eq(parsed.activity()), isNull()))
                .thenReturn(trip);

        GpxTripImportResponse response = service.importGpx(USER_ID, file());

        assertThat(response.pointCount()).isEqualTo(2);
        assertThat(response.trip()).isEqualTo(trip);
    }

    @Test
    void importGpx_SameStartTimeExists_ThrowsConflict() {
        when(gpxTrackParser.parse(any())).thenReturn(track("Evening run", null));
        when(tripService.hasTripStartingAt(USER_ID, START)).thenReturn(true);

        assertThatThrownBy(() -> service.importGpx(USER_ID, file()))
                .isInstanceOf(TripAlreadyImportedException.class);
        verify(tripService, never()).importTrip(anyLong(), any(), any(), any());
    }

    @Test
    void importGpx_ParserRejectsFile_PropagatesBadRequest() {
        when(gpxTrackParser.parse(any())).thenThrow(new IllegalArgumentException("bad"));

        assertThatThrownBy(() -> service.importGpx(USER_ID, file()))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("bad");
    }

    @Test
    void tripName_NoName_UsesSportAndOsloDate() {
        // 22:30 UTC is already the next day in Oslo.
        assertThat(service.tripName(track(null, "cross_country_skiing")))
                .isEqualTo("Cross country skiing 2026-09-20");
        assertThat(service.tripName(track(null, null))).isEqualTo("GPX activity 2026-09-20");
    }

    @Test
    void tripName_VeryLongName_IsTruncated() {
        assertThat(service.tripName(track("x".repeat(300), null))).hasSize(255);
    }
}
