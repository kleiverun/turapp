import { useEffect, useRef } from 'react';
import { useMap } from 'react-leaflet';
import L from 'leaflet';

/**
 * Zoomer kartet slik at hele linja er synlig.
 * Tilpasser bare når koordinatene faktisk endres, ikke ved hver re-render,
 * ellers hopper kartet tilbake mens brukeren panorerer/zoomer.
 */
export function FitBounds({ positions }: { positions: [number, number][] }) {
  const map = useMap();
  const lastFitted = useRef<string | null>(null);
  const signature =
    positions.length > 1
      ? `${positions.length}:${positions[0]}:${positions[positions.length - 1]}`
      : null;

  useEffect(() => {
    if (signature === null || signature === lastFitted.current) return;
    lastFitted.current = signature;
    map.fitBounds(L.latLngBounds(positions), { padding: [40, 40] });
    // positions er med vilje utelatt: en ny array-referanse betyr ikke nye data.
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [map, signature]);
  return null;
}
