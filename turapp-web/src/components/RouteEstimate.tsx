import { useState } from 'react';
import {
  ACTIVITY_TYPES,
  effectivePaceMps,
  estimatedSeconds,
  formatDistance,
  formatDuration,
  formatPace,
} from '../utils/pace';

interface Props {
  distanceMeters: number;
  /** Brukerens snittfart fra historikken (m/s), eller null for standardtempo. */
  personal: number | null;
  pointCount?: number;
}

/** Distanse, estimert tid og tempo for en rute, med valg av aktivitet. */
export function RouteEstimate({ distanceMeters, personal, pointCount }: Props) {
  const [activityKey, setActivityKey] = useState(ACTIVITY_TYPES[0].key);
  const activity = ACTIVITY_TYPES.find((a) => a.key === activityKey) ?? ACTIVITY_TYPES[0];

  return (
    <div className="route-estimate">
      <div className="chip-row" role="group" aria-label="Aktivitet">
        {ACTIVITY_TYPES.map((a) => (
          <button
            key={a.key}
            type="button"
            className={a.key === activityKey ? 'chip chip-active' : 'chip'}
            aria-pressed={a.key === activityKey}
            onClick={() => setActivityKey(a.key)}
          >
            {a.label}
          </button>
        ))}
      </div>

      <div className="stats-grid">
        <div className="stat">
          <span className="stat-label">Distanse</span>
          <span className="stat-value">{formatDistance(distanceMeters)}</span>
        </div>
        <div className="stat">
          <span className="stat-label">Est. tid</span>
          <span className="stat-value">
            {formatDuration(estimatedSeconds(distanceMeters, activity, personal))}
          </span>
        </div>
        <div className="stat">
          <span className="stat-label">Tempo</span>
          <span className="stat-value">{formatPace(effectivePaceMps(activity, personal))}</span>
        </div>
        {pointCount != null && (
          <div className="stat">
            <span className="stat-label">Punkter</span>
            <span className="stat-value">{pointCount}</span>
          </div>
        )}
      </div>

      <p className="muted small">
        {personal != null
          ? 'Estimatet er justert etter tempoet fra turene dine.'
          : 'Estimatet bruker standardtempo. Med minst to turer brukes ditt eget tempo.'}
      </p>
    </div>
  );
}
