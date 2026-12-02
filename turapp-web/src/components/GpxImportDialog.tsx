import { useRef, useState, type ChangeEvent } from 'react';
import { Link } from 'react-router-dom';
import type { RouteResponse, TripResponse } from '../api/types';
import { importGpxTrip } from '../api/trips';
import { getRoutePoints, importGpxRoute } from '../api/routes';
import { errorMessage } from '../api/client';
import { useAuth } from '../auth/AuthContext';
import { usePersonalPace } from '../hooks/usePersonalPace';
import { totalDistanceMeters } from '../utils/geo';
import { formatDistance, formatDuration, formatPace } from '../utils/pace';
import { RouteEstimate } from './RouteEstimate';

export type GpxKind = 'trip' | 'route';

type Result =
  | { kind: 'trip'; trip: TripResponse; pointCount: number }
  | { kind: 'route'; routes: { route: RouteResponse; distanceMeters: number }[] };

interface Props {
  /** Hvilket valg som er markert når dialogen åpnes. */
  defaultKind: GpxKind;
  onTripImported?: (trip: TripResponse) => void;
  onRoutesImported?: (routes: RouteResponse[]) => void;
}

const KINDS: { kind: GpxKind; label: string; hint: string }[] = [
  {
    kind: 'trip',
    label: 'Tur jeg har gått',
    hint: 'Et registrert spor med tidspunkter, f.eks. fra klokka, Strava eller en annen app. Lagres i «Mine turer».',
  },
  {
    kind: 'route',
    label: 'Planlagt rute',
    hint: 'En rute du vil gå. Tidspunkter trengs ikke. Lagres i «Mine ruter», og du får estimert tid.',
  },
];

/** "Importer GPX"-knapp som åpner en dialog for å importere en tur eller en planlagt rute. */
export function GpxImportDialog({ defaultKind, onTripImported, onRoutesImported }: Props) {
  const { user } = useAuth();
  const dialog = useRef<HTMLDialogElement>(null);
  const fileInput = useRef<HTMLInputElement>(null);
  const [open, setOpen] = useState(false);
  const [kind, setKind] = useState<GpxKind>(defaultKind);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [result, setResult] = useState<Result | null>(null);
  const { personal } = usePersonalPace(user?.id, open);

  function show() {
    setKind(defaultKind);
    setError(null);
    setResult(null);
    setOpen(true);
    dialog.current?.showModal();
  }

  function close() {
    dialog.current?.close();
  }

  async function handleFile(e: ChangeEvent<HTMLInputElement>) {
    const file = e.target.files?.[0];
    e.target.value = ''; // samme fil kan velges igjen etter en feil
    if (!file || !user) return;

    setBusy(true);
    setError(null);
    setResult(null);
    try {
      if (kind === 'trip') {
        const res = await importGpxTrip(user.id, file);
        setResult({ kind: 'trip', trip: res.trip, pointCount: res.pointCount });
        onTripImported?.(res.trip);
      } else {
        const res = await importGpxRoute(user.id, file);
        onRoutesImported?.(res.routes);
        const withDistance = await Promise.all(
          res.routes.map(async (route) => ({
            route,
            distanceMeters: totalDistanceMeters(await getRoutePoints(route.id)),
          })),
        );
        setResult({ kind: 'route', routes: withDistance });
      }
    } catch (err) {
      setError(errorMessage(err));
    } finally {
      setBusy(false);
    }
  }

  const selected = KINDS.find((k) => k.kind === kind)!;

  return (
    <>
      <button className="btn-primary" type="button" onClick={show}>
        Importer GPX
      </button>

      <dialog
        ref={dialog}
        className="import-dialog"
        aria-labelledby="gpx-import-title"
        onClose={() => setOpen(false)}
      >
        <div className="import-dialog-header">
          <h2 id="gpx-import-title">Importer GPX</h2>
          <button className="btn-ghost small" type="button" onClick={close} aria-label="Lukk">
            ✕
          </button>
        </div>

        {!result && (
          <>
            <p className="muted small">Hva inneholder filen?</p>
            <div className="chip-row" role="radiogroup" aria-label="Type import">
              {KINDS.map((k) => (
                <button
                  key={k.kind}
                  type="button"
                  role="radio"
                  aria-checked={k.kind === kind}
                  className={k.kind === kind ? 'chip chip-active' : 'chip'}
                  disabled={busy}
                  onClick={() => {
                    setKind(k.kind);
                    setError(null);
                  }}
                >
                  {k.label}
                </button>
              ))}
            </div>
            <p className="muted small">{selected.hint}</p>

            <input
              ref={fileInput}
              className="visually-hidden"
              type="file"
              accept=".gpx,application/gpx+xml"
              onChange={handleFile}
              aria-label="Velg GPX-fil"
              tabIndex={-1}
            />
            {error && <p className="error-text">{error}</p>}
            <div className="sidebar-actions">
              <button
                className="btn-primary"
                type="button"
                disabled={busy}
                onClick={() => fileInput.current?.click()}
              >
                {busy ? 'Importerer…' : 'Velg fil'}
              </button>
            </div>
          </>
        )}

        {result?.kind === 'trip' && (
          <div role="status">
            <p className="success-text">
              Importerte <Link to={`/trips/${result.trip.id}`}>{result.trip.name}</Link> (
              {result.pointCount} punkter).
            </p>
            <TripSummary trip={result.trip} />
          </div>
        )}

        {result?.kind === 'route' && (
          <div role="status">
            {result.routes.map(({ route, distanceMeters }) => (
              <div key={route.id} className="import-result">
                <p className="success-text">
                  Importerte <Link to={`/routes/${route.id}`}>{route.name}</Link> som planlagt rute.
                </p>
                <RouteEstimate
                  distanceMeters={distanceMeters}
                  personal={personal}
                  pointCount={route.pointCount}
                />
              </div>
            ))}
          </div>
        )}

        {result && (
          <div className="sidebar-actions">
            <button className="btn-secondary" type="button" onClick={() => setResult(null)}>
              Importer en til
            </button>
            <button className="btn-ghost" type="button" onClick={close}>
              Lukk
            </button>
          </div>
        )}
      </dialog>
    </>
  );
}

function TripSummary({ trip }: { trip: TripResponse }) {
  const distance = trip.distanceMeters ?? 0;
  const duration = trip.durationSeconds ?? 0;
  return (
    <div className="stats-grid">
      <div className="stat">
        <span className="stat-label">Distanse</span>
        <span className="stat-value">{formatDistance(distance)}</span>
      </div>
      <div className="stat">
        <span className="stat-label">Varighet</span>
        <span className="stat-value">{formatDuration(duration)}</span>
      </div>
      <div className="stat">
        <span className="stat-label">Snitt-tempo</span>
        <span className="stat-value">
          {distance > 0 && duration > 0 ? formatPace(distance / duration) : '–'}
        </span>
      </div>
    </div>
  );
}
