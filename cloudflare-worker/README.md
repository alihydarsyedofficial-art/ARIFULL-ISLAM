# TRICK A4IF TUBE — Free Cloudflare Edge Acceleration (v2.1)

[![Deploy to Cloudflare](https://deploy.workers.cloudflare.com/button)](https://deploy.workers.cloudflare.com/?url=https://github.com/alihydarsyedofficial-art/TRICK-A4IF/tree/main/cloudflare-worker)

Deploy this zero-cost Cloudflare Worker (100,000 free requests/day per Worker across 300+ global PoPs) to reduce video buffering, extract direct InnerTube streams on Cloudflare's edge IP, and speed up feed & media stream delivery across Android and Web.

## 1-Click Free Deploy (60 Seconds)
1. Click **Deploy to Cloudflare** above (or tap **Deploy to Cloudflare (1-Click)** inside the Android / Web Admin Panel).
2. Sign in to your free **Cloudflare Dashboard**, authorize GitHub access, and click **Deploy**.
3. Copy your live `https://trick-a4if-edge.<your-subdomain>.workers.dev` URL.
4. Open the **Admin Panel -> Mirror Health & Cloudflare Edge**, paste your Primary URL (and optionally up to 5 free Backup Worker URLs for automatic failover), tap **Test All Workers**, and tap **Apply & Sync**.

## Optional: YouTube Bot-Check Bypass Cookies (Server Secret Only)
Never commit or hardcode `www.youtube.com_cookies.txt` into source code or client builds. To enable authenticated Web/Embed/TV InnerTube fallback on Cloudflare Edge, upload the file strictly as a private Cloudflare Worker secret:

```bash
npx wrangler secret put YOUTUBE_COOKIES_TXT < www.youtube.com_cookies.txt
```

Or encode it as single-line Base64 (`YOUTUBE_COOKIE_B64`) in the Cloudflare Dashboard → **Settings → Variables and Secrets** (Type: **Secret**). Verify status via `GET /health` (`youtubeCookieConfigured: true`, raw cookie values are never returned).
