package com.ole.turapp.service;

import com.ole.turapp.exception.ElevationUnavailableException;
import org.springframework.stereotype.Service;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestTemplate;

import java.util.List;
import java.util.Map;

/**
 * Fetches terrain elevations from the OpenTopoData public API (EU-DEM 25 m).
 *
 * Rate limit: 1 request / second, 100 locations / request, shared across all
 * callers — so requests are serialized and throttled globally, not per call.
 * Self-host at https://www.opentopodata.org/ for better throughput.
 */
@Service
public class ElevationService {

    private static final String URL_BASE =
            "https://api.opentopodata.org/v1/eudem25m?locations=";
    private static final int BATCH = 100;
    private static final long MIN_INTERVAL_MS = 1_100;
    private static final int MAX_ATTEMPTS = 4;

    private final RestTemplate http = new RestTemplate();
    private long lastRequestAt = 0;

    /**
     * Returns one elevation (metres above sea level) per (lats[i], lons[i]) pair.
     * Points outside DEM coverage (e.g. ocean) get 0.0.
     *
     * @throws ElevationUnavailableException if the API cannot be reached or keeps
     *         rate-limiting us. Failing loudly matters: zero-filled gaps look like
     *         cliffs to the router and silently break routing.
     */
    public synchronized double[] fetchElevations(double[] lats, double[] lons) {
        int n = lats.length;
        double[] elevs = new double[n];

        for (int start = 0; start < n; start += BATCH) {
            int end = Math.min(start + BATCH, n);
            StringBuilder sb = new StringBuilder();
            for (int i = start; i < end; i++) {
                if (i > start) sb.append('|');
                sb.append(lats[i]).append(',').append(lons[i]);
            }

            List<Map<String, Object>> results = fetchBatch(URL_BASE + sb, end - start);
            for (int i = 0; i < results.size(); i++) {
                Object elev = results.get(i).get("elevation");
                if (elev instanceof Number) elevs[start + i] = ((Number) elev).doubleValue();
            }
        }
        return elevs;
    }

    @SuppressWarnings("unchecked")
    private List<Map<String, Object>> fetchBatch(String url, int expected) {
        for (int attempt = 1; attempt <= MAX_ATTEMPTS; attempt++) {
            throttle(attempt);
            try {
                Map<String, Object> body = http.getForObject(url, Map.class);
                List<Map<String, Object>> results =
                        body == null ? null : (List<Map<String, Object>>) body.get("results");
                if (results != null && results.size() == expected) return results;
            } catch (HttpClientErrorException.TooManyRequests e) {
                // rate limited — back off and retry
            } catch (Exception e) {
                if (attempt == MAX_ATTEMPTS)
                    throw new ElevationUnavailableException("Elevation service unavailable. Try again shortly.");
            }
        }
        throw new ElevationUnavailableException("Elevation service is busy. Try again in a minute.");
    }

    /** Waits so consecutive requests are at least MIN_INTERVAL_MS apart, longer on retries. */
    private void throttle(int attempt) {
        long wait = lastRequestAt + MIN_INTERVAL_MS * attempt - System.currentTimeMillis();
        if (wait > 0) {
            try { Thread.sleep(wait); } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new ElevationUnavailableException("Elevation lookup interrupted.");
            }
        }
        lastRequestAt = System.currentTimeMillis();
    }
}
