/**
 * Two-layer VPN / Proxy / Tor detection for Cloudflare Workers.
 * Layer 1 (always active, zero API key): Cloudflare request.cf Tor & hosting/VPN ASN heuristics.
 * Layer 2 (pluggable real API): proxycheck.io (v3 boolean fields), ipinfo.io, or iphub.info.
 * Never fabricates results; clearly reports provider configuration status to Admin Health.
 */

const MEDIUM_CONFIDENCE_VPN_ASNS = new Set([
  13335, // Cloudflare Warp / hosting note — treated cautiously below
  60068, // Datacamp / CDN77 (VPN exit networks)
  212238, // Datacamp Limited
  9009, // M247 Europe
  20473, // Choopa / Vultr
  14061, // DigitalOcean
  16509, // Amazon AWS
  15169, // Google Cloud
  24940, // Hetzner
  16276, // OVH
  63949, // Akamai / Linode
  49981, // WorldStream
  396356, // Latitude.sh
  136787, // PacketHub / NordVPN
  206092, // Securi / Proton hosting
]);

// Exclude Cloudflare 13335 from automatic ASN block so standard Cloudflare traffic isn't misflagged
const HIGH_RISK_HOSTING_ASNS = new Set(
  [...MEDIUM_CONFIDENCE_VPN_ASNS].filter((asn) => asn !== 13335),
);

export function getVpnProviderStatus(env) {
  const provider = String(env?.VPN_PROVIDER || 'proxycheck').trim().toLowerCase();
  const hasKey = String(env?.VPN_API_KEY || '').trim().length > 0;
  return {
    provider,
    apiKeyConfigured: hasKey,
    layer1Active: true,
    layer2Active: hasKey,
    warning: hasKey
      ? ''
      : `VPN_API_KEY is not configured. Running Layer-1 Cloudflare edge heuristics only (set via: npx wrangler secret put VPN_API_KEY).`,
  };
}

function runLayer1Heuristic(request) {
  const cf = request.cf || {};
  const country = String(cf.country || '').toUpperCase();
  const asn = Number(cf.asn || 0);
  const asOrg = String(cf.asOrganization || '').toLowerCase();

  if (country === 'T1') {
    return {
      isVpn: true,
      isTor: true,
      isProxy: true,
      isHosting: true,
      confidence: 'high',
      source: 'cloudflare-edge-tor',
      reason: 'TOR_EXIT_NODE',
      asn,
      country,
      asOrganization: cf.asOrganization || '',
    };
  }

  const orgLooksLikeVpn =
    /\b(nordvpn|expressvpn|surfshark|mullvad|proton\s*ag|windscribe|cyberghost|pia\b|private\s*internet\s*access|ipvanish|hide\.me|m247|datacamp|packethub)\b/.test(
      asOrg,
    );

  if (orgLooksLikeVpn || HIGH_RISK_HOSTING_ASNS.has(asn)) {
    return {
      isVpn: orgLooksLikeVpn,
      isTor: false,
      isProxy: orgLooksLikeVpn,
      isHosting: HIGH_RISK_HOSTING_ASNS.has(asn),
      confidence: orgLooksLikeVpn ? 'high' : 'medium',
      source: 'cloudflare-edge-asn',
      reason: orgLooksLikeVpn ? 'VPN_ASN_ORG_MATCH' : 'DATACENTER_HOSTING_ASN',
      asn,
      country,
      asOrganization: cf.asOrganization || '',
    };
  }

  return {
    isVpn: false,
    isTor: false,
    isProxy: false,
    isHosting: false,
    confidence: 'low',
    source: 'cloudflare-edge-clean',
    reason: 'CLEAN',
    asn,
    country,
    asOrganization: cf.asOrganization || '',
  };
}

async function queryLayer2Provider(ip, env) {
  const apiKey = String(env?.VPN_API_KEY || '').trim();
  if (!apiKey || !ip || ip === 'unknown' || ip === '127.0.0.1' || ip === '::1') {
    return null;
  }
  const provider = String(env?.VPN_PROVIDER || 'proxycheck').trim().toLowerCase();
  const controller = new AbortController();
  const timer = setTimeout(() => controller.abort(), 3500);
  try {
    if (provider === 'ipinfo') {
      const res = await fetch(
        `https://ipinfo.io/${encodeURIComponent(ip)}/json?token=${encodeURIComponent(apiKey)}`,
        { signal: controller.signal, headers: { Accept: 'application/json' } },
      );
      if (!res.ok) return { error: `ipinfo_${res.status}` };
      const data = await res.json();
      const priv = data?.privacy || {};
      const flagged = Boolean(priv.vpn || priv.proxy || priv.tor || priv.relay);
      return {
        isVpn: Boolean(priv.vpn || priv.relay),
        isTor: Boolean(priv.tor),
        isProxy: Boolean(priv.proxy),
        isHosting: Boolean(priv.hosting),
        confidence: flagged ? 'high' : 'high',
        source: 'ipinfo',
        reason: priv.tor ? 'TOR_EXIT' : priv.vpn ? 'VPN_DETECTED' : priv.proxy ? 'PROXY_DETECTED' : 'CLEAN',
      };
    }

    if (provider === 'iphub') {
      const res = await fetch(`https://v2.api.iphub.info/ip/${encodeURIComponent(ip)}`, {
        signal: controller.signal,
        headers: { 'X-Key': apiKey, Accept: 'application/json' },
      });
      if (!res.ok) return { error: `iphub_${res.status}` };
      const data = await res.json();
      const block = Number(data?.block || 0);
      return {
        isVpn: block === 1,
        isTor: false,
        isProxy: block === 1,
        isHosting: block === 1 || block === 2,
        confidence: block === 1 ? 'high' : block === 2 ? 'medium' : 'high',
        source: 'iphub',
        reason: block === 1 ? 'VPN_OR_PROXY_BLOCK' : block === 2 ? 'MIXED_HOSTING' : 'CLEAN',
      };
    }

    // Default: proxycheck.io v3 boolean structure (falls back cleanly to v2 yes/no fields)
    const res = await fetch(
      `https://proxycheck.io/v3/${encodeURIComponent(ip)}?key=${encodeURIComponent(apiKey)}`,
      { signal: controller.signal, headers: { Accept: 'application/json' } },
    );
    if (!res.ok) return { error: `proxycheck_${res.status}` };
    const data = await res.json();
    const entry = data?.[ip];
    if (!entry) return null;
    const detections = entry.detections || {};
    const isVpn = detections.vpn === true || entry.type === 'VPN' || entry.proxy === 'yes';
    const isProxy = detections.proxy === true || entry.proxy === 'yes';
    const isTor = detections.tor === true;
    const isHosting = detections.hosting === true || entry.type === 'Hosting';
    return {
      isVpn,
      isTor,
      isProxy,
      isHosting,
      confidence: isVpn || isTor || isProxy ? 'high' : 'high',
      source: 'proxycheck',
      reason: isTor ? 'TOR_EXIT' : isVpn ? 'VPN_DETECTED' : isProxy ? 'PROXY_DETECTED' : 'CLEAN',
    };
  } catch {
    return { error: 'vpn_provider_timeout' };
  } finally {
    clearTimeout(timer);
  }
}

export async function inspectClientVpn(request, ip, env, { failPolicy = 'open', allowlistedIps = [] } = {}) {
  const allowSet = new Set(allowlistedIps.map((s) => String(s || '').trim()).filter(Boolean));
  if (allowSet.has(ip)) {
    return {
      isVpn: false,
      isBlockedByVpn: false,
      allowlisted: true,
      confidence: 'high',
      source: 'admin-allowlist',
      reason: 'ALLOWLISTED_IP',
      providerError: null,
    };
  }

  // Check Cloudflare Cache API first (15-min TTL)
  const cacheUrl = `https://edge-vpn-cache.internal/v1/${encodeURIComponent(ip)}`;
  let cache = null;
  try {
    if (typeof caches !== 'undefined' && caches.default) {
      cache = caches.default;
      const hit = await cache.match(cacheUrl);
      if (hit) {
        return await hit.json();
      }
    }
  } catch {
    cache = null;
  }

  const l1 = runLayer1Heuristic(request);
  const l2 = await queryLayer2Provider(ip, env);

  let result;
  if (l2 && !l2.error) {
    const isBlockedByVpn = Boolean(l2.isVpn || l2.isTor || l2.isProxy || l1.isTor);
    result = {
      isVpn: Boolean(l2.isVpn || l1.isVpn),
      isTor: Boolean(l2.isTor || l1.isTor),
      isProxy: Boolean(l2.isProxy || l1.isProxy),
      isHosting: Boolean(l2.isHosting || l1.isHosting),
      isBlockedByVpn,
      allowlisted: false,
      confidence: l2.confidence,
      source: l2.source,
      reason: isBlockedByVpn ? l2.reason || l1.reason : 'CLEAN',
      country: l1.country,
      asn: l1.asn,
      asOrganization: l1.asOrganization,
      providerError: null,
    };
  } else {
    const providerError = l2?.error || null;
    const isBlockedByVpn =
      Boolean(l1.isTor || (l1.isVpn && l1.confidence === 'high')) ||
      (providerError && failPolicy === 'closed');
    result = {
      ...l1,
      isBlockedByVpn,
      allowlisted: false,
      providerError,
      reason: providerError && failPolicy === 'closed' ? 'VPN_CHECK_FAIL_CLOSED' : l1.reason,
    };
  }

  if (cache && !result.providerError) {
    try {
      await cache.put(
        cacheUrl,
        new Response(JSON.stringify(result), {
          headers: { 'Content-Type': 'application/json', 'Cache-Control': 'public, max-age=900' },
        }),
      );
    } catch {
      // Cache API best effort
    }
  }

  return result;
}
