import { useEffect, useState } from 'react';
import { listTrips } from '../api/trips';
import { personalPaceMps } from '../utils/pace';

/**
 * Brukerens snittfart (m/s) fra turhistorikken, og hvor mange turer den bygger på.
 * `personal` er null til historikken er lastet, eller hvis det er for få turer.
 */
export function usePersonalPace(userId: number | undefined, enabled = true) {
  const [personal, setPersonal] = useState<number | null>(null);
  const [tripCount, setTripCount] = useState(0);

  useEffect(() => {
    if (userId == null || !enabled) return;
    let cancelled = false;
    listTrips(userId)
      .then((trips) => {
        if (cancelled) return;
        setPersonal(personalPaceMps(trips));
        setTripCount(trips.length);
      })
      .catch(() => {
        /* historikk er valgfri — standardtempo brukes */
      });
    return () => {
      cancelled = true;
    };
  }, [userId, enabled]);

  return { personal, tripCount };
}
