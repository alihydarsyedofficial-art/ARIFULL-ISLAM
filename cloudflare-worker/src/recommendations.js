/**
 * Edge-cached recommendation candidate pool endpoint (`GET /api/recommendations`).
 * Feeds the client-side ranker (`web/src/shared/recommendations/ranker.ts`) with fast,
 * zero-cost regional & category candidate pools without burning Firestore quota.
 */

import { jsonResponse } from './config.js';

const stats = { requests: 0, cacheHits: 0, cacheMisses: 0, lastRefreshMs: 0 };

export function getRecommendationCacheStats() {
  return { ...stats };
}

export async function handleRecommendations(request, reqUrl, env, allowedOrigin, fetchTrendingFn) {
  stats.requests += 1;
  const zone = String(reqUrl.searchParams.get('zone') || 'all').trim().toLowerCase().slice(0, 32);
  const region = String(reqUrl.searchParams.get('region') || 'US').trim().toUpperCase().slice(0, 8);
  const q = String(reqUrl.searchParams.get('q') || '').trim().slice(0, 80);

  const cacheUrl = `https://edge-recs-cache.internal/v1/${encodeURIComponent(zone)}/${encodeURIComponent(region)}/${encodeURIComponent(q.toLowerCase())}`;
  let cache = null;
  try {
    if (typeof caches !== 'undefined' && caches.default) {
      cache = caches.default;
      const hit = await cache.match(cacheUrl);
      if (hit) {
        stats.cacheHits += 1;
        const data = await hit.json();
        return jsonResponse(data, 200, allowedOrigin, {
          'Cache-Control': 'public, max-age=300',
          'X-Edge-Cache': 'HIT',
        });
      }
    }
  } catch {
    cache = null;
  }

  stats.cacheMisses += 1;
  let items = [];
  if (typeof fetchTrendingFn === 'function') {
    try {
      const result = await fetchTrendingFn({ zone, region, q });
      if (Array.isArray(result)) items = result.slice(0, 48);
    } catch {
      items = [];
    }
  }

  stats.lastRefreshMs = Date.now();
  const payload = {
    ok: true,
    zone,
    region,
    candidateCount: items.length,
    items,
    source: items.length > 0 ? 'edge-pool' : 'client-ranker-only',
    ts: stats.lastRefreshMs,
  };

  if (cache && items.length > 0) {
    try {
      await cache.put(
        cacheUrl,
        new Response(JSON.stringify(payload), {
          headers: { 'Content-Type': 'application/json', 'Cache-Control': 'public, max-age=600' },
        }),
      );
    } catch {
      // Cache API best effort
    }
  }

  return jsonResponse(payload, 200, allowedOrigin, {
    'Cache-Control': 'public, max-age=300',
    'X-Edge-Cache': 'MISS',
  });
}
