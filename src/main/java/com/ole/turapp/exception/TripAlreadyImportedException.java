package com.ole.turapp.exception;

/** The user already has a trip for this imported activity. */
public class TripAlreadyImportedException extends RuntimeException {
    public TripAlreadyImportedException(String message) {
        super(message);
    }
}
