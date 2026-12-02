package com.ole.turapp.service;

import com.ole.turapp.dto.TripCreateRequest;
import com.ole.turapp.dto.TripEndRequest;
import com.ole.turapp.dto.TripResponse;
import com.ole.turapp.dto.TripUpdateRequest;
import com.ole.turapp.model.TrackPoint;
import com.ole.turapp.model.Trip;
import com.ole.turapp.model.User;
import com.ole.turapp.model.Visibility;
import com.ole.turapp.exception.NotFoundException;
import com.ole.turapp.repository.TrackPointRepository;
import com.ole.turapp.repository.TripRepository;
import com.ole.turapp.repository.UserRepository;
import com.ole.turapp.service.FitActivityParser.ParsedActivity;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Arrays;
import java.util.List;

@Service
public class TripService {

    private final TripRepository tripRepository;
    private final UserRepository userRepository;
    private final TrackPointRepository trackPointRepository;

    public TripService(TripRepository tripRepository, UserRepository userRepository,
                       TrackPointRepository trackPointRepository) {
        this.tripRepository = tripRepository;
        this.userRepository = userRepository;
        this.trackPointRepository = trackPointRepository;
    }

    public TripResponse createTrip(Long userId, TripCreateRequest request) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new NotFoundException("Did not find user"));

        Trip trip = new Trip();
        trip.setUser(user);
        trip.setName(request.name());
        trip.setNotes(request.notes());
        Visibility visibility = parseVisibility(request.visibility());
        if (visibility != null) {
            trip.setVisibility(visibility);
        }
        trip.setStartedAt(Instant.now());

        Trip savedTrip = tripRepository.save(trip);

        return toResponse(savedTrip);
    }

    /** Saves an already finished activity (e.g. from Garmin) as a trip with all its track points. */
    @Transactional
    public TripResponse importTrip(Long userId, String name, ParsedActivity activity, Long garminActivityId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new NotFoundException("Did not find user"));

        Trip trip = new Trip(name, user);
        trip.setGarminActivityId(garminActivityId);
        trip.setStartedAt(activity.startedAt());
        trip.setEndedAt(activity.endedAt());
        trip.setDurationSeconds(activity.durationSeconds());
        trip.setDistanceMeters(activity.distanceMeters());
        Trip savedTrip = tripRepository.save(trip);

        List<TrackPoint> points = activity.points().stream()
                .map(p -> {
                    TrackPoint point = new TrackPoint(savedTrip, p.latitude(), p.longitude(), p.timestamp());
                    point.setAltitude(p.altitude());
                    return point;
                })
                .toList();
        trackPointRepository.saveAll(points);

        return toResponse(savedTrip);
    }

    public boolean isGarminActivityImported(Long userId, Long garminActivityId) {
        return tripRepository.existsByUserIdAndGarminActivityId(userId, garminActivityId);
    }

    /** True if the user has a trip with exactly this start time (used to catch re-imports). */
    public boolean hasTripStartingAt(Long userId, Instant startedAt) {
        return tripRepository.existsByUserIdAndStartedAt(userId, startedAt);
    }

    public List<TripResponse> getTripsForUser(Long userId) {
        return tripRepository.findByUserId(userId).stream()
                .map(this::toResponse)
                .toList();
    }

    public TripResponse getTrip(Long userId, Long tripId) {
        return toResponse(findOwnedTrip(userId, tripId));
    }

    public TripResponse updateTrip(Long userId, Long tripId, TripUpdateRequest request) {
        Trip trip = findOwnedTrip(userId, tripId);
        if (request.name() != null && !request.name().isBlank()) {
            trip.setName(request.name());
        }
        if (request.notes() != null) {
            trip.setNotes(request.notes());
        }
        return toResponse(tripRepository.save(trip));
    }

    public TripResponse endTrip(Long userId, Long tripId, TripEndRequest request) {
        Trip trip = findOwnedTrip(userId, tripId);
        if (trip.getEndedAt() != null) {
            throw new IllegalArgumentException("Trip has already ended");
        }
        if (request.distanceMeters() != null) {
            if (request.distanceMeters() < 0) {
                throw new IllegalArgumentException("distanceMeters cannot be negative");
            }
            trip.setDistanceMeters(request.distanceMeters());
        }
        if (request.durationSeconds() != null) {
            if (request.durationSeconds() < 0) {
                throw new IllegalArgumentException("durationSeconds cannot be negative");
            }
            trip.setDurationSeconds(request.durationSeconds());
        }
        trip.setEndedAt(Instant.now());
        return toResponse(tripRepository.save(trip));
    }

    @Transactional
    public void deleteTrip(Long userId, Long tripId) {
        Trip trip = findOwnedTrip(userId, tripId);
        trackPointRepository.deleteByTripId(tripId);
        tripRepository.delete(trip);
    }

    /** Someone else's trip looks the same as a missing one, so ids can't be probed. */
    private Trip findOwnedTrip(Long userId, Long tripId) {
        return tripRepository.findByIdAndUserId(tripId, userId)
                .orElseThrow(() -> new NotFoundException("Did not find a trip"));
    }

    private Visibility parseVisibility(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            return Visibility.valueOf(value.trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException(
                    "Invalid visibility '" + value + "'. Allowed values: " + Arrays.toString(Visibility.values()));
        }
    }

    private TripResponse toResponse(Trip trip) {
        return new TripResponse(
                trip.getId(),
                trip.getName(),
                trip.getNotes(),
                trip.getDistanceMeters(),
                trip.getDurationSeconds(),
                trip.getVisibility() != null ? trip.getVisibility().name() : null,
                trip.getStartedAt(),
                trip.getEndedAt()
        );
    }
}