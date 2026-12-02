package com.ole.turapp.dto;

/**
 * Result of importing a GPX track as a trip: how many GPS points were saved,
 * and the created trip.
 */
public record GpxTripImportResponse(
        int pointCount,
        TripResponse trip
) {}
