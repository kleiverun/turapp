import { api } from './client';
import type { TrackPoint, TripResponse } from './types';

export async function listTrips(userId: number): Promise<TripResponse[]> {
  const res = await api.get<TripResponse[]>(`/users/${userId}/trips`);
  return res.data;
}

export async function getTrip(userId: number, tripId: number): Promise<TripResponse> {
  const res = await api.get<TripResponse>(`/users/${userId}/trips/${tripId}`);
  return res.data;
}

export async function getTrackPoints(tripId: number): Promise<TrackPoint[]> {
  const res = await api.get<{ tripId: number; points: TrackPoint[] }>(
    `/trips/${tripId}/trackpoints`,
  );
  return res.data.points;
}

export interface GpxTripImportResponse {
  pointCount: number;
  trip: TripResponse;
}

/** Laster opp en GPX-fil med et registrert spor (<trk>) og lagrer det som en tur. */
export async function importGpxTrip(userId: number, file: File): Promise<GpxTripImportResponse> {
  const form = new FormData();
  form.append('file', file);
  // Content-Type: undefined lar nettleseren sette multipart-grensen selv.
  const res = await api.post<GpxTripImportResponse>(`/users/${userId}/trips/import`, form, {
    headers: { 'Content-Type': undefined },
  });
  return res.data;
}
