package com.ole.turapp.service;

import com.ole.turapp.dto.TrackPointCreateRequest;
import com.ole.turapp.dto.TrackPointData;
import com.ole.turapp.dto.TrackPointListResponse;
import com.ole.turapp.exception.NotFoundException;
import com.ole.turapp.model.TrackPoint;
import com.ole.turapp.model.Trip;
import com.ole.turapp.repository.TrackPointRepository;
import com.ole.turapp.repository.TripRepository;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class TrackPointService {

    private final TrackPointRepository trackPointRepository;
    private final TripRepository tripRepository;

    public TrackPointService(TrackPointRepository trackPointRepository, TripRepository tripRepository) {
        this.trackPointRepository = trackPointRepository;
        this.tripRepository = tripRepository;
    }

    public TrackPointListResponse addPoints(Long userId, TrackPointCreateRequest request) {
        Trip trip = tripRepository.findByIdAndUserId(request.tripId(), userId)
                .orElseThrow(() -> new NotFoundException("Did not find trip with id " + request.tripId()));

        if (request.points() == null || request.points().isEmpty()) {
            throw new IllegalArgumentException("Request must contain at least one trackpoint");
        }

        List<TrackPoint> pointsToSave = request.points().stream()
                .map(data -> toEntity(data, trip))
                .toList();

        List<TrackPoint> savedPoints = trackPointRepository.saveAll(pointsToSave);

        List<TrackPointData> responseData = savedPoints.stream()
                .map(this::toData)
                .toList();

        return new TrackPointListResponse(trip.getId(), responseData);
    }

    public TrackPointListResponse getPointsForTrip(Long userId, Long tripId) {
        tripRepository.findByIdAndUserId(tripId, userId)
                .orElseThrow(() -> new NotFoundException("Did not find trip with id " + tripId));

        List<TrackPoint> points = trackPointRepository.findByTripIdOrderByTimestampAsc(tripId);

        List<TrackPointData> responseData = points.stream()
                .map(this::toData)
                .toList();

        return new TrackPointListResponse(tripId, responseData);
    }

    private TrackPoint toEntity(TrackPointData data, Trip trip) {
        if (data.latitude() == null || data.longitude() == null || data.recordedAt() == null) {
            throw new IllegalArgumentException(
                    "Trackpoint is missing a required field: latitude, longitude and recordedAt cannot be null");
        }
        TrackPoint point = new TrackPoint(
                trip,
                data.latitude(),
                data.longitude(),
                data.recordedAt()
        );
        point.setAltitude(data.altitude());
        return point;
    }

    private TrackPointData toData(TrackPoint point) {
        return new TrackPointData(
                point.getLatitude(),
                point.getLongitude(),
                point.getTimestamp(),
                point.getAltitude()
        );
    }
}