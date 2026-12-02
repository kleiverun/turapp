package com.ole.turapp.controller;

import com.ole.turapp.config.AuthUtils;
import com.ole.turapp.dto.GpxTripImportResponse;
import com.ole.turapp.dto.TripCreateRequest;
import com.ole.turapp.dto.TripEndRequest;
import com.ole.turapp.dto.TripResponse;
import com.ole.turapp.dto.TripUpdateRequest;
import com.ole.turapp.service.GpxTripService;
import com.ole.turapp.service.TripService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.List;

@RestController
@RequestMapping("/api/users/{userId}/trips")
public class TripController {

    private final TripService tripService;
    private final GpxTripService gpxTripService;

    public TripController(TripService tripService, GpxTripService gpxTripService) {
        this.tripService = tripService;
        this.gpxTripService = gpxTripService;
    }

    /** Imports a recorded GPX track ({@code <trk>}) as a finished trip. */
    @PostMapping(value = "/import", consumes = "multipart/form-data")
    public ResponseEntity<GpxTripImportResponse> importGpx(
            @PathVariable Long userId,
            @RequestParam("file") MultipartFile file) throws IOException {
        AuthUtils.requireOwner(userId);
        if (file == null || file.isEmpty()) {
            throw new IllegalArgumentException("No file was uploaded (the 'file' field is empty)");
        }
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(gpxTripService.importGpx(userId, file.getInputStream()));
    }

    @PostMapping
    public ResponseEntity<TripResponse> createTrip(
            @PathVariable Long userId,
            @RequestBody TripCreateRequest request) {
        AuthUtils.requireOwner(userId);
        return ResponseEntity.status(HttpStatus.CREATED).body(tripService.createTrip(userId, request));
    }

    @GetMapping
    public List<TripResponse> getTrips(@PathVariable Long userId) {
        AuthUtils.requireOwner(userId);
        return tripService.getTripsForUser(userId);
    }

    @GetMapping("/{tripId}")
    public TripResponse getTrip(@PathVariable Long userId, @PathVariable Long tripId) {
        AuthUtils.requireOwner(userId);
        return tripService.getTrip(userId, tripId);
    }

    @PatchMapping("/{tripId}")
    public TripResponse updateTrip(
            @PathVariable Long userId,
            @PathVariable Long tripId,
            @RequestBody TripUpdateRequest request) {
        AuthUtils.requireOwner(userId);
        return tripService.updateTrip(userId, tripId, request);
    }

    @DeleteMapping("/{tripId}")
    public ResponseEntity<Void> deleteTrip(@PathVariable Long userId, @PathVariable Long tripId) {
        AuthUtils.requireOwner(userId);
        tripService.deleteTrip(userId, tripId);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/{tripId}/end")
    public TripResponse endTrip(
            @PathVariable Long userId,
            @PathVariable Long tripId,
            @RequestBody TripEndRequest request) {
        AuthUtils.requireOwner(userId);
        return tripService.endTrip(userId, tripId, request);
    }
}
