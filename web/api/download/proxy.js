const handler = require('../download.js');

module.exports = async function proxyHandler(req, res) {
  if (typeof handler === 'function') {
    return handler(req, res);
  }
  if (handler && typeof handler.default === 'function') {
    return handler.default(req, res);
  }
  res.statusCode = 500;
  res.setHeader('Content-Type', 'application/json; charset=utf-8');
  res.end(JSON.stringify({ ok: false, error: 'Download proxy handler unavailable.' }));
};