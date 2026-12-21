/**
 * Canonical re-export wrapper for standalone `/web` deployments.
 * All download handler logic lives in the single source of truth at `../../api/download.js`.
 */
module.exports = require('../../api/download.js');
