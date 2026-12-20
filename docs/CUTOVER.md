# Vercel to Cloudflare Workers Cutover Guide — TRICK A4IF TUBE

This checklist safely migrates **Web**, **Windows `.exe` (Electron)**, and **Android `.apk`** from Vercel to Cloudflare Workers (`*.workers.dev`) free tier with **Firebase Spark Plan**.

## 1. Prerequisites
- Cloudflare free account + `wrangler` CLI (`npm i -g wrangler` or `npx wrangler`).
- Firebase project `gen-lang-client-0516833605` (Firestore DB: `ai-studio-android-tricka4i-11db460a-bf51-4912-9a2a-b3437c898ad2`).
- Service Account JSON downloaded from **Firebase Console → Project Settings → Service Accounts → Generate new private key**.

## 2. Configure Cloudflare Worker Secrets (Free Tier)
Run from the repository root (never commit secret values into git or `wrangler.toml`):

```bash
npx wrangler login
npx wrangler secret put FIREBASE_SERVICE_ACCOUNT_JSON
npx wrangler secret put SESSION_HMAC_SECRET      # min 24 random characters
npx wrangler secret put ADMIN_EMAILS             # e.g. alihydarsyedofficial@gmail.com
npx wrangler secret put ADMIN_UIDS               # optional comma-separated Firebase UIDs
npx wrangler secret put VPN_API_KEY              # proxycheck.io / ipinfo.io / iphub.info free key
# Optional translation helpers:
npx wrangler secret put MYMEMORY_EMAIL
npx wrangler secret put ALLOWED_ORIGINS          # comma-separated custom origins if using custom domain
```

## 3. Optional Free Cloudflare Workers AI Translation Binding
In `wrangler.toml`, uncomment:
```toml
[ai]
binding = "AI"
```
This activates `@cf/meta/m2m100-1.2b` as Tier-1 Worker subtitle translation before falling back to MyMemory.

## 4. Deploy Cloudflare Worker + Web Assets
```bash
npx wrangler deploy
```
Note the live URL printed by Wrangler, e.g. `https://trick-a4if.<your-subdomain>.workers.dev`.

## 5. Deploy Firestore Rules & Composite Indexes
```bash
firebase deploy --only firestore:rules,firestore:indexes
```

## 6. Publish Dynamic Endpoint Config & Cut Over
1. Open the deployed Web App (`https://trick-a4if.<your-subdomain>.workers.dev`).
2. Sign in to the **Master Admin Panel** with your verified Google account.
3. Open **Cloudflare Security Studio → Settings**.
4. Paste your live Worker URL (`https://trick-a4if.<your-subdomain>.workers.dev`).
5. Click **Save & Publish Endpoints**. This writes both server-only `admin_settings/global` and public-read `app_config/endpoints`, dynamically switching Web, `.exe`, and `.apk` clients without rebuilding.

## 7. Verify Before Disconnecting Vercel
- [ ] `GET https://trick-a4if.<your-subdomain>.workers.dev/health` returns `"version": "3.0.0"` and `"ok": true`.
- [ ] **System Health** tab inside Admin Panel shows Firestore `Connected`, HMAC `Configured`, and VPN Layer-2 `Active` (or expected warning if `VPN_API_KEY` not yet set).
- [ ] Test **1 invalid activation code** → shows `1 attempt(s) remaining`.
- [ ] Test **2nd invalid activation code** → device & IP permanently blocked in **Blocked** tab; confirm 1-click **Unblock** restores access.
- [ ] Test **VPN active** → access pauses while VPN/Proxy/1.1.1.1/AdGuard is on and logs a non-permanent `VPN_ACTIVE_ALERT` to Admin; disconnecting restores access.
- [ ] Verify video playback (MP4/HLS), `CC` captions & translation, `⋮` overflow menu, and `Cast TV`.
- [ ] Confirm Electron `.exe` and Android `.apk` read `app_config/endpoints` cleanly (hardcoded Vercel fallbacks are disabled across all clients).
- [ ] Keep `ORIGIN_API_BASE` unset in `wrangler.toml` so traffic stays strictly on Cloudflare Workers.

## 8. Disconnecting Vercel
Once all checks above pass for 48 hours:
1. Mark **Vercel → Cloudflare Cutover Complete** in Admin Settings.
2. Disconnect/delete the Vercel deployment in your Vercel dashboard.
