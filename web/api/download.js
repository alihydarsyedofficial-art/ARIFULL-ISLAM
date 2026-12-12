/**
 * Canonical re-export wrapper for Vercel deployments rooted inside `/web`.
 * All download handler logic lives in the single source of truth at `../../api/download.js`.
 */
module.exports = require('../../api/download.js');
