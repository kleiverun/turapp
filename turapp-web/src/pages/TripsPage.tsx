import { useEffect, useRef, useState, type ChangeEvent } from 'react';
import { Link } from 'react-router-dom';
import type { TripResponse } from '../api/types';
import { importGpxTrip, listTrips } from '../api/trips';
import { errorMessage } from '../api/client';
import { useAuth } from '../auth/AuthContext';
import { formatDistance, formatDuration } from '../utils/pace';

export function TripsPage() {
  const { user } = useAuth();
  const [trips, setTrips] = useState<TripResponse[] | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [importing, setImporting] = useState(false);
  const [importError, setImportError] = useState<string | null>(null);
  const [imported, setImported] = useState<{ trip: TripResponse; pointCount: number } | null>(null);
  const fileInput = useRef<HTMLInputElement>(null);

  async function handleFile(e: ChangeEvent<HTMLInputElement>) {
    const file = e.target.files?.[0];
    e.target.value = ''; // samme fil kan velges igjen etter en feil
    if (!file || !user) return;

    setImporting(true);
    setImportError(null);
    setImported(null);
    try {
      const result = await importGpxTrip(user.id, file);
      setImported(result);
      setTrips((prev) =>
        [result.trip, ...(prev ?? [])].sort((a, b) => b.startedAt.localeCompare(a.startedAt)),
      );
    } catch (err) {
      setImportError(errorMessage(err));
    } finally {
      setImporting(false);
    }
  }

  useEffect(() => {
    if (!user) return;
    listTrips(user.id)
      .then((t) => setTrips([...t].sort((a, b) => b.startedAt.localeCompare(a.startedAt))))
      .catch((err) => setError(errorMessage(err)));
  }, [user]);

  return (
    <div className="page">
      <div className="page-header">
        <div>
          <h1>Mine turer</h1>
          <p className="muted">Turer registrert med mobilappen eller importert fra GPX.</p>
        </div>
        <input
          ref={fileInput}
          className="visually-hidden"
          type="file"
          accept=".gpx,application/gpx+xml"
          onChange={handleFile}
          aria-label="Velg GPX-fil"
          tabIndex={-1}
        />
        <button
          className="btn-primary"
          type="button"
          disabled={importing}
          onClick={() => fileInput.current?.click()}
        >
          {importing ? 'Importerer…' : 'Importer GPX'}
        </button>
      </div>

      {importError && <p className="error-text">{importError}</p>}
      {imported && (
        <p className="success-text" role="status">
          Importerte <Link to={`/trips/${imported.trip.id}`}>{imported.trip.name}</Link> med{' '}
          {imported.pointCount} punkter.
        </p>
      )}
      {error && <p className="error-text">{error}</p>}
      {trips && trips.length === 0 && (
        <p className="empty-state">Ingen turer ennå. Start en tur fra mobilappen!</p>
      )}

      <ul className="card-list">
        {trips?.map((trip) => (
          <li key={trip.id}>
            <Link className="card-row" to={`/trips/${trip.id}`}>
              <div>
                <span className="card-title">{trip.name}</span>
                <span className="card-subtitle">
                  {new Date(trip.startedAt).toLocaleString('nb-NO', {
                    dateStyle: 'short',
                    timeStyle: 'short',
                  })}
                  {trip.distanceMeters != null && ` • ${formatDistance(trip.distanceMeters)}`}
                  {trip.durationSeconds != null && ` • ${formatDuration(trip.durationSeconds)}`}
                </span>
              </div>
              <span className="card-chevron">›</span>
            </Link>
          </li>
        ))}
      </ul>
    </div>
  );
}
