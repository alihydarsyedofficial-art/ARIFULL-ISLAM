/**
 * Canonical re-export wrapper for standalone `/web` deployments.
 * All backend logic lives in the single source of truth at `../../api/yt.js`
 * so fixes and endpoints never drift between root and `/web/api`.
 */
module.exports = require('../../api/yt.js');
