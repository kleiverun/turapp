package com.ole.turapp.service;

import com.ole.turapp.dto.TripCreateRequest;
import com.ole.turapp.dto.TripEndRequest;
import com.ole.turapp.dto.TripResponse;
import com.ole.turapp.dto.TripUpdateRequest;
import com.ole.turapp.exception.NotFoundException;
import com.ole.turapp.model.Role;
import com.ole.turapp.model.TrackPoint;
import com.ole.turapp.model.Trip;
import com.ole.turapp.model.User;
import com.ole.turapp.model.Visibility;
import com.ole.turapp.repository.TrackPointRepository;
import com.ole.turapp.repository.TripRepository;
import com.ole.turapp.repository.UserRepository;
import com.ole.turapp.service.FitActivityParser.ParsedActivity;
import com.ole.turapp.service.FitActivityParser.ParsedPoint;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Instant;
import java.util.Collections;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TripServiceTest {

    private static final Long OWNER_ID = 1L;

    @Mock
    private UserRepository userRepository;

    @Mock
    private TripRepository tripRepository;

    @Mock
    private TrackPointRepository trackPointRepository;

    @InjectMocks
    private TripService tripService;

    private TripCreateRequest validRequest(String name, String notes) {
        return new TripCreateRequest(name, notes, "PRIVATE");
    }

    @Test
    void testCreateTrip_UserDoesNotExist_ThrowsException() {
        // Arrange
        TripCreateRequest request = validRequest("Testtrip", "Notes of a test");
        Long testId = 900L;
        when(userRepository.findById(testId)).thenReturn(Optional.empty());

        // Act & Assert
        assertThatThrownBy(() -> tripService.createTrip(testId, request))
                .isInstanceOf(NotFoundException.class)
                .hasMessage("Did not find user");
    }

    @Test
    void testCreateTrip_Success() {
        // Arrange
        Long userId = 1L;
        User existingUser = new User("email@gmail.com", "hashedPassword", "user1", Role.USER);
        TripCreateRequest request = validRequest("Testtrip", "Notes of a test");

        when(userRepository.findById(userId)).thenReturn(Optional.of(existingUser));
        when(tripRepository.save(any(Trip.class))).thenAnswer(invocation -> {
            Trip tripArg = invocation.getArgument(0);
            tripArg.setId(1L);
            return tripArg;
        });

        // Act
        TripResponse response = tripService.createTrip(userId, request);

        // Assert
        verify(userRepository).findById(userId);
        ArgumentCaptor<Trip> tripCaptor = ArgumentCaptor.forClass(Trip.class);
        verify(tripRepository).save(tripCaptor.capture());
        Trip savedTrip = tripCaptor.getValue();
        assertThat(savedTrip.getUser()).isEqualTo(existingUser);
        assertThat(savedTrip.getStartedAt()).isNotNull();

        assertThat(response.id()).isEqualTo(1L);
        assertThat(response.name()).isEqualTo("Testtrip");
        assertThat(response.notes()).isEqualTo("Notes of a test");
        assertThat(response.visibility()).isEqualTo("PRIVATE");
        assertThat(response.startedAt()).isNotNull();
        assertThat(response.endedAt()).isNull();
    }

    @Test
    void testCreateTrip_BlankVisibility_KeepsDefaultVisibility() {
        // Arrange
        Long userId = 1L;
        User existingUser = new User("email@gmail.com", "hashedPassword", "user1", Role.USER);
        TripCreateRequest request = new TripCreateRequest("Testtrip", "Notes", "  ");

        when(userRepository.findById(userId)).thenReturn(Optional.of(existingUser));
        when(tripRepository.save(any(Trip.class))).thenAnswer(invocation -> invocation.getArgument(0));

        // Act
        TripResponse response = tripService.createTrip(userId, request);

        // Assert
        assertThat(response.visibility()).isEqualTo(Visibility.PRIVATE.name());
    }

    @Test
    void testGetTripsForUser_Success() {
        // Arrange
        Long userId = 1L;
        User existingUser = new User("email@gmail.com", "hashedPassword", "user1", Role.USER);
        ReflectionTestUtils.setField(existingUser, "id", userId);

        Trip existingTrip = new Trip();
        existingTrip.setName("TestTrip");
        existingTrip.setUser(existingUser);

        when(tripRepository.findByUserId(userId)).thenReturn(List.of(existingTrip));

        // Act
        List<TripResponse> allUsersTrips = tripService.getTripsForUser(userId);

        // Assert
        assertThat(allUsersTrips)
                .hasSize(1)
                .extracting(TripResponse::name)
                .containsExactly("TestTrip");
    }

    @Test
    void testGetTripsForUser_NoTrips_ReturnsEmptyList() {
        // Arrange
        Long userId = 1L;
        when(tripRepository.findByUserId(userId)).thenReturn(Collections.emptyList());

        // Act
        List<TripResponse> allUsersTrips = tripService.getTripsForUser(userId);

        // Assert
        assertThat(allUsersTrips).isEmpty();
    }

    @Test
    void testGetTrip_Success() {
        // Arrange
        Long tripId = 1L;
        User existingUser = new User("email@gmail.com", "hashedPassword", "user1", Role.USER);

        Trip existingTrip = new Trip();
        existingTrip.setId(tripId);
        existingTrip.setName("TestTrip");
        existingTrip.setUser(existingUser);

        when(tripRepository.findByIdAndUserId(tripId, OWNER_ID)).thenReturn(Optional.of(existingTrip));

        // Act
        TripResponse response = tripService.getTrip(OWNER_ID, tripId);

        // Assert
        assertThat(response).isNotNull();
        assertThat(response.name()).isEqualTo("TestTrip");
    }

    @Test
    void testGetTrip_DoesNotExist_ThrowsException() {
        // Arrange
        Long tripId = 900L;
        when(tripRepository.findByIdAndUserId(tripId, OWNER_ID)).thenReturn(Optional.empty());

        // Act & Assert
        assertThatThrownBy(() -> tripService.getTrip(OWNER_ID, tripId))
                .isInstanceOf(NotFoundException.class)
                .hasMessage("Did not find a trip");
    }

    @Test
    void testCreateTrip_InvalidVisibility_ThrowsException() {
        // Arrange
        Long userId = 1L;
        User existingUser = new User("email@gmail.com", "hashedPassword", "user1", Role.USER);
        TripCreateRequest request = new TripCreateRequest("Testtrip", "Notes", "NOT_A_VISIBILITY");

        when(userRepository.findById(userId)).thenReturn(Optional.of(existingUser));

        // Act & Assert
        assertThatThrownBy(() -> tripService.createTrip(userId, request))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void testUpdateTrip_Success() {
        // Arrange
        Long tripId = 1L;
        Trip existingTrip = new Trip();
        existingTrip.setId(tripId);
        existingTrip.setName("OldName");
        existingTrip.setNotes("OldNotes");

        TripUpdateRequest request = new TripUpdateRequest("NewName", "NewNotes");

        when(tripRepository.findByIdAndUserId(tripId, OWNER_ID)).thenReturn(Optional.of(existingTrip));
        when(tripRepository.save(any(Trip.class))).thenAnswer(invocation -> invocation.getArgument(0));

        // Act
        TripResponse response = tripService.updateTrip(OWNER_ID, tripId, request);

        // Assert
        assertThat(response.name()).isEqualTo("NewName");
        assertThat(response.notes()).isEqualTo("NewNotes");
    }

    @Test
    void testUpdateTrip_BlankName_KeepsExistingName() {
        // Arrange
        Long tripId = 1L;
        Trip existingTrip = new Trip();
        existingTrip.setId(tripId);
        existingTrip.setName("OldName");
        existingTrip.setNotes("OldNotes");

        TripUpdateRequest request = new TripUpdateRequest("  ", null);

        when(tripRepository.findByIdAndUserId(tripId, OWNER_ID)).thenReturn(Optional.of(existingTrip));
        when(tripRepository.save(any(Trip.class))).thenAnswer(invocation -> invocation.getArgument(0));

        // Act
        TripResponse response = tripService.updateTrip(OWNER_ID, tripId, request);

        // Assert
        assertThat(response.name()).isEqualTo("OldName");
        assertThat(response.notes()).isEqualTo("OldNotes");
    }

    @Test
    void testUpdateTrip_DoesNotExist_ThrowsException() {
        // Arrange
        Long tripId = 900L;
        TripUpdateRequest request = new TripUpdateRequest("NewName", "NewNotes");
        when(tripRepository.findByIdAndUserId(tripId, OWNER_ID)).thenReturn(Optional.empty());

        // Act & Assert
        assertThatThrownBy(() -> tripService.updateTrip(OWNER_ID, tripId, request))
                .isInstanceOf(NotFoundException.class)
                .hasMessage("Did not find a trip");
    }

    @Test
    void testEndTrip_Success() {
        // Arrange
        Long tripId = 1L;
        Trip existingTrip = new Trip();
        existingTrip.setId(tripId);
        existingTrip.setName("TestTrip");

        TripEndRequest request = new TripEndRequest(5000.0, 3600L);

        when(tripRepository.findByIdAndUserId(tripId, OWNER_ID)).thenReturn(Optional.of(existingTrip));
        when(tripRepository.save(any(Trip.class))).thenAnswer(invocation -> invocation.getArgument(0));

        // Act
        TripResponse response = tripService.endTrip(OWNER_ID, tripId, request);

        // Assert
        assertThat(response.distanceMeters()).isEqualTo(5000.0);
        assertThat(response.durationSeconds()).isEqualTo(3600L);
        assertThat(response.endedAt()).isNotNull();
    }

    @Test
    void testEndTrip_NullDistanceAndDuration_OnlySetsEndedAt() {
        // Arrange
        Long tripId = 1L;
        Trip existingTrip = new Trip();
        existingTrip.setId(tripId);
        existingTrip.setDistanceMeters(1234.0);
        existingTrip.setDurationSeconds(60L);

        TripEndRequest request = new TripEndRequest(null, null);

        when(tripRepository.findByIdAndUserId(tripId, OWNER_ID)).thenReturn(Optional.of(existingTrip));
        when(tripRepository.save(any(Trip.class))).thenAnswer(invocation -> invocation.getArgument(0));

        // Act
        TripResponse response = tripService.endTrip(OWNER_ID, tripId, request);

        // Assert
        assertThat(response.distanceMeters()).isEqualTo(1234.0);
        assertThat(response.durationSeconds()).isEqualTo(60L);
        assertThat(response.endedAt()).isNotNull();
    }

    @Test
    void testEndTrip_AlreadyEnded_ThrowsException() {
        // Arrange
        Long tripId = 1L;
        Trip existingTrip = new Trip();
        existingTrip.setId(tripId);
        existingTrip.setEndedAt(java.time.Instant.now());

        TripEndRequest request = new TripEndRequest(5000.0, 3600L);

        when(tripRepository.findByIdAndUserId(tripId, OWNER_ID)).thenReturn(Optional.of(existingTrip));

        // Act & Assert
        assertThatThrownBy(() -> tripService.endTrip(OWNER_ID, tripId, request))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Trip has already ended");
    }

    @Test
    void testEndTrip_NegativeDistance_ThrowsException() {
        // Arrange
        Long tripId = 1L;
        Trip existingTrip = new Trip();
        existingTrip.setId(tripId);

        TripEndRequest request = new TripEndRequest(-1.0, 3600L);

        when(tripRepository.findByIdAndUserId(tripId, OWNER_ID)).thenReturn(Optional.of(existingTrip));

        // Act & Assert
        assertThatThrownBy(() -> tripService.endTrip(OWNER_ID, tripId, request))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("distanceMeters cannot be negative");
    }

    @Test
    void testEndTrip_NegativeDuration_ThrowsException() {
        // Arrange
        Long tripId = 1L;
        Trip existingTrip = new Trip();
        existingTrip.setId(tripId);

        TripEndRequest request = new TripEndRequest(5000.0, -1L);

        when(tripRepository.findByIdAndUserId(tripId, OWNER_ID)).thenReturn(Optional.of(existingTrip));

        // Act & Assert
        assertThatThrownBy(() -> tripService.endTrip(OWNER_ID, tripId, request))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("durationSeconds cannot be negative");
    }

    @Test
    void testEndTrip_DoesNotExist_ThrowsException() {
        // Arrange
        Long tripId = 900L;
        TripEndRequest request = new TripEndRequest(5000.0, 3600L);
        when(tripRepository.findByIdAndUserId(tripId, OWNER_ID)).thenReturn(Optional.empty());

        // Act & Assert
        assertThatThrownBy(() -> tripService.endTrip(OWNER_ID, tripId, request))
                .isInstanceOf(NotFoundException.class)
                .hasMessage("Did not find a trip");
    }

    @Test
    void testDeleteTrip_Success() {
        // Arrange
        Long tripId = 1L;
        Trip existingTrip = new Trip();
        existingTrip.setId(tripId);

        when(tripRepository.findByIdAndUserId(tripId, OWNER_ID)).thenReturn(Optional.of(existingTrip));

        // Act
        tripService.deleteTrip(OWNER_ID, tripId);

        // Assert
        InOrder inOrder = inOrder(trackPointRepository, tripRepository);
        inOrder.verify(trackPointRepository).deleteByTripId(tripId);
        inOrder.verify(tripRepository).delete(existingTrip);
    }

    @Test
    void testDeleteTrip_DoesNotExist_ThrowsException() {
        // Arrange
        Long tripId = 900L;
        when(tripRepository.findByIdAndUserId(tripId, OWNER_ID)).thenReturn(Optional.empty());

        // Act & Assert
        assertThatThrownBy(() -> tripService.deleteTrip(OWNER_ID, tripId))
                .isInstanceOf(NotFoundException.class)
                .hasMessage("Did not find a trip");

        verify(trackPointRepository, never()).deleteByTripId(any());
        verify(tripRepository, never()).delete(any());
    }

    @Test
    @SuppressWarnings("unchecked")
    void testImportTrip_SavesFinishedTripAndTrackPoints() {
        // Arrange
        User user = new User("email@gmail.com", "hashedPassword", "user1", Role.USER);
        Instant start = Instant.parse("2026-09-19T16:09:38Z");
        ParsedActivity activity = new ParsedActivity("HIKING", start, start.plusSeconds(5886), 5886, 2713.3,
                List.of(new ParsedPoint(60.04, 9.34, 652.0, start),
                        new ParsedPoint(60.05, 9.35, null, start.plusSeconds(10))));
        when(userRepository.findById(1L)).thenReturn(Optional.of(user));
        when(tripRepository.save(any(Trip.class))).thenAnswer(inv -> {
            Trip trip = inv.getArgument(0);
            trip.setId(7L);
            return trip;
        });

        // Act
        TripResponse response = tripService.importTrip(1L, "Hiking 2026-09-19", activity, 24431089654L);

        // Assert
        ArgumentCaptor<Trip> tripCaptor = ArgumentCaptor.forClass(Trip.class);
        verify(tripRepository).save(tripCaptor.capture());
        Trip saved = tripCaptor.getValue();
        assertThat(saved.getUser()).isSameAs(user);
        assertThat(saved.getName()).isEqualTo("Hiking 2026-09-19");
        assertThat(saved.getStartedAt()).isEqualTo(start);
        assertThat(saved.getEndedAt()).isEqualTo(start.plusSeconds(5886));
        assertThat(saved.getDurationSeconds()).isEqualTo(5886);
        assertThat(saved.getDistanceMeters()).isEqualTo(2713.3);
        assertThat(saved.getVisibility()).isEqualTo(Visibility.PRIVATE);
        assertThat(saved.getGarminActivityId()).isEqualTo(24431089654L);

        ArgumentCaptor<List<TrackPoint>> pointsCaptor = ArgumentCaptor.forClass(List.class);
        verify(trackPointRepository).saveAll(pointsCaptor.capture());
        List<TrackPoint> points = pointsCaptor.getValue();
        assertThat(points).hasSize(2);
        assertThat(points).allSatisfy(p -> assertThat(p.getTrip()).isSameAs(saved));
        assertThat(points.get(0).getLatitude()).isEqualTo(60.04);
        assertThat(points.get(0).getLongitude()).isEqualTo(9.34);
        assertThat(points.get(0).getAltitude()).isEqualTo(652.0);
        assertThat(points.get(0).getTimestamp()).isEqualTo(start);
        assertThat(points.get(1).getAltitude()).isNull();

        assertThat(response.id()).isEqualTo(7L);
        assertThat(response.name()).isEqualTo("Hiking 2026-09-19");
    }

    @Test
    void testImportTrip_UserDoesNotExist_ThrowsException() {
        // Arrange
        ParsedActivity activity = new ParsedActivity("HIKING", Instant.now(), Instant.now(), 0, 0, List.of());
        when(userRepository.findById(900L)).thenReturn(Optional.empty());

        // Act & Assert
        assertThatThrownBy(() -> tripService.importTrip(900L, "Hiking", activity, 24431089654L))
                .isInstanceOf(NotFoundException.class)
                .hasMessage("Did not find user");

        verify(tripRepository, never()).save(any());
        verify(trackPointRepository, never()).saveAll(any());
    }
}