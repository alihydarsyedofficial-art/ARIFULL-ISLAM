import React, { useEffect, useState } from 'react';
import {
  CheckCircle2,
  ChevronDown,
  Cloud,
  Eye,
  Flag,
  Globe,
  Loader2,
  MessageSquare,
  RefreshCw,
  ShieldAlert,
  ShieldCheck,
} from 'lucide-react';
import type { AppLanguage, MediaItem, MovieVerificationResult } from '../types';
import { getCachedMovieVerification, verifyMovieAuthenticityWeb } from '../utils/movieVerifyApi';

interface MovieVerifyCommentsPanelProps {
  media: MediaItem;
  apiBaseUrl: string;
  appLanguage: AppLanguage;
  externalVerification?: MovieVerificationResult;
  onVerificationReady?: (result: MovieVerificationResult) => void;
  isReportedFake?: boolean;
  onReportFake?: (media: MediaItem) => void;
}

export const MovieVerifyCommentsPanel: React.FC<MovieVerifyCommentsPanelProps> = ({
  media,
  apiBaseUrl,
  appLanguage,
  externalVerification,
  onVerificationReady,
  isReportedFake = false,
  onReportFake,
}) => {
  const [expanded, setExpanded] = useState(false);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [result, setResult] = useState<MovieVerificationResult | null>(
    () => externalVerification || getCachedMovieVerification(media.id) || null,
  );

  useEffect(() => {
    const cached = externalVerification || getCachedMovieVerification(media.id) || null;
    setResult(cached);
    setError(null);
    setLoading(false);
  }, [media.id, externalVerification]);

  const runVerify = async (forceRefresh = false) => {
    setLoading(true);
    setError(null);
    try {
      const res = await verifyMovieAuthenticityWeb(media, apiBaseUrl, appLanguage, forceRefresh);
      setResult(res);
      onVerificationReady?.(res);
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Could not verify movie right now.');
    } finally {
      setLoading(false);
    }
  };

  const handleToggle = () => {
    const next = !expanded;
    setExpanded(next);
    if (next && !result && !loading) {
      void runVerify(false);
    }
  };

  const isVerifiedReal = result?.verdict === 'VERIFIED_REAL';
  const isNonVerified = result?.verdict === 'NON_VERIFIED_FAKE';
  const accent = isVerifiedReal ? '#16a34a' : isNonVerified ? '#ef4444' : '#38bdf8';

  const headerTitle =
    appLanguage === 'bn'
      ? 'AI মুভি ভেরিফাই ও কমেন্ট অ্যানালাইসিস'
      : appLanguage === 'hi'
        ? 'AI मूवी वेरिफाई और कमेंट्स'
        : 'AI Movie Verify & Viewer Comments';

  const badgeText = loading
    ? 'Checking...'
    : isVerifiedReal
      ? '✓ Verified • Real'
      : isNonVerified
        ? '⚠ Non-Verified'
        : 'AI Verify';

  return (
    <div
      style={{
        marginTop: 10,
        borderRadius: 14,
        border: `1px solid ${result || expanded ? `${accent}66` : 'rgba(255,255,255,0.12)'}`,
        background: 'rgba(18, 22, 32, 0.78)',
        overflow: 'hidden',
      }}
    >
      <button
        type="button"
        onClick={handleToggle}
        style={{
          width: '100%',
          minHeight: 50,
          padding: '10px 14px',
          background: 'transparent',
          border: 'none',
          color: '#f8fafc',
          display: 'flex',
          alignItems: 'center',
          justifyContent: 'space-between',
          gap: 10,
          cursor: 'pointer',
          textAlign: 'left',
        }}
      >
        <div style={{ display: 'flex', alignItems: 'center', gap: 10, minWidth: 0, flex: 1 }}>
          <div
            style={{
              width: 32,
              height: 32,
              borderRadius: 10,
              background: `${accent}24`,
              color: accent,
              display: 'flex',
              alignItems: 'center',
              justifyContent: 'center',
              flexShrink: 0,
            }}
          >
            {loading ? (
              <Loader2 size={16} className="spin" />
            ) : isVerifiedReal ? (
              <ShieldCheck size={17} />
            ) : isNonVerified ? (
              <ShieldAlert size={17} />
            ) : (
              <MessageSquare size={16} />
            )}
          </div>
          <div style={{ minWidth: 0, flex: 1 }}>
            <div style={{ display: 'flex', alignItems: 'center', gap: 8, flexWrap: 'wrap' }}>
              <span style={{ fontWeight: 700, fontSize: 13 }}>{headerTitle}</span>
              <span
                style={{
                  fontSize: 11,
                  fontWeight: 800,
                  padding: '2px 8px',
                  borderRadius: 999,
                  background: `${accent}26`,
                  color: accent,
                }}
              >
                {badgeText}
              </span>
            </div>
            <div
              style={{
                fontSize: 12,
                color: '#94a3b8',
                whiteSpace: 'nowrap',
                overflow: 'hidden',
                textOverflow: 'ellipsis',
              }}
            >
              {loading
                ? 'Inspecting thumbnail, Google/Web facts & viewer comments…'
                : result?.detectedRealTitle
                  ? `AI Real Title: ${result.detectedRealTitle}`
                  : 'Tap to check fake vs real movie title, thumbnail & viewer comments'}
            </div>
          </div>
        </div>
        <ChevronDown
          size={18}
          style={{
            color: '#94a3b8',
            transform: expanded ? 'rotate(180deg)' : 'rotate(0deg)',
            transition: 'transform 180ms ease',
            flexShrink: 0,
          }}
        />
      </button>

      {expanded && (
        <div style={{ padding: '0 14px 14px', borderTop: '1px solid rgba(255,255,255,0.08)' }}>
          {loading ? (
            <div style={{ padding: '16px 0', display: 'flex', alignItems: 'center', justifyContent: 'center', gap: 8, color: '#cbd5e1', fontSize: 13 }}>
              <Loader2 size={16} className="spin" />
              <span>Scanning thumbnail, Wikipedia/iTunes & real YouTube comments…</span>
            </div>
          ) : error ? (
            <div style={{ padding: '12px 0', color: '#fca5a5', fontSize: 13 }}>
              <p style={{ margin: '0 0 8px' }}>{error}</p>
              <button
                type="button"
                onClick={() => void runVerify(true)}
                className="pill-btn"
                style={{ minHeight: 40, padding: '6px 14px' }}
              >
                <RefreshCw size={14} /> Retry Verification
              </button>
            </div>
          ) : result ? (
            <div style={{ display: 'flex', flexDirection: 'column', gap: 10, paddingTop: 12 }}>
              <div
                style={{
                  padding: 12,
                  borderRadius: 12,
                  background: `${accent}16`,
                  border: `1px solid ${accent}4d`,
                }}
              >
                <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: 4 }}>
                  <span style={{ fontSize: 12, fontWeight: 800, color: accent }}>
                    {isVerifiedReal ? '✓ VERIFIED • 100% REAL MATCH' : '⚠ NON-VERIFIED • FAKE / MISMATCH'}
                  </span>
                  {result.confidencePercent > 0 && (
                    <span style={{ fontSize: 11, color: '#cbd5e1' }}>{result.confidencePercent}% confidence</span>
                  )}
                </div>
                <div style={{ fontSize: 11, color: '#94a3b8' }}>AI Suggested Real Movie / Natok Name:</div>
                <div style={{ fontSize: 15, fontWeight: 800, color: '#f8fafc', marginTop: 2 }}>
                  {result.detectedRealTitle || result.uploadedTitle}
                </div>
                {result.fakeTitleDetected && result.uploadedTitle && (
                  <div style={{ fontSize: 12, color: '#fca5a5', marginTop: 4 }}>
                    Uploaded Title (Flagged): {result.uploadedTitle}
                  </div>
                )}
                {(result.thumbnailVsVideoMismatch ||
                  result.isNonMovieBlogOrVlog ||
                  (result.inVideoFramesChecked || 0) > 0 ||
                  result.fromCloudCache ||
                  (result.communityFakeReports || 0) > 0 ||
                  result.communityFlagged) && (
                  <div style={{ display: 'flex', gap: 6, flexWrap: 'wrap', marginTop: 6 }}>
                    {result.thumbnailVsVideoMismatch && (
                      <span
                        style={{
                          fontSize: 10.5,
                          fontWeight: 800,
                          padding: '2px 8px',
                          borderRadius: 999,
                          background: 'rgba(239,68,68,0.24)',
                          color: '#fecaca',
                        }}
                      >
                        ⚠ Hero / Inside-Video Mismatch
                      </span>
                    )}
                    {result.isNonMovieBlogOrVlog && (
                      <span
                        style={{
                          fontSize: 10.5,
                          fontWeight: 800,
                          padding: '2px 8px',
                          borderRadius: 999,
                          background: 'rgba(245,158,11,0.22)',
                          color: '#fde68a',
                        }}
                      >
                        ⚠ Non-Movie Vlog/Blog Detected
                      </span>
                    )}
                    {result.fromCloudCache && (
                      <span
                        style={{
                          fontSize: 10.5,
                          fontWeight: 700,
                          padding: '2px 8px',
                          borderRadius: 999,
                          background: 'rgba(56,189,248,0.18)',
                          color: '#bae6fd',
                          display: 'inline-flex',
                          alignItems: 'center',
                          gap: 4,
                        }}
                      >
                        <Cloud size={11} /> Global Cloud Cache
                      </span>
                    )}
                    {((result.communityFakeReports || 0) > 0 || result.communityFlagged) && (
                      <span
                        style={{
                          fontSize: 10.5,
                          fontWeight: 800,
                          padding: '2px 8px',
                          borderRadius: 999,
                          background: result.communityFlagged
                            ? 'rgba(220,38,38,0.32)'
                            : 'rgba(245,158,11,0.22)',
                          border: result.communityFlagged
                            ? '1px solid rgba(248,113,113,0.55)'
                            : '1px solid rgba(251,191,36,0.45)',
                          color: result.communityFlagged ? '#fecaca' : '#fde68a',
                        }}
                      >
                        🚩{' '}
                        {result.communityFlagged
                          ? `Community Flagged (${result.communityFakeReports || 3})`
                          : `${result.communityFakeReports || 1} Community Report${(result.communityFakeReports || 1) > 1 ? 's' : ''}`}
                      </span>
                    )}
                    {(result.inVideoFramesChecked || 0) > 0 && (
                      <span
                        style={{
                          fontSize: 10.5,
                          fontWeight: 700,
                          padding: '2px 8px',
                          borderRadius: 999,
                          background: 'rgba(56,189,248,0.18)',
                          color: '#bae6fd',
                        }}
                      >
                        {result.inVideoFramesChecked} In-Video Frames Audited • 72h Cache
                      </span>
                    )}
                  </div>
                )}
              </div>

              {result.channelReputation &&
                (result.channelReputation.status === 'FAKE_UPLOADER_CHANNEL' ||
                  result.channelReputation.status === 'SUSPICIOUS') && (
                  <div
                    style={{
                      padding: '10px 12px',
                      borderRadius: 10,
                      background:
                        result.channelReputation.status === 'FAKE_UPLOADER_CHANNEL'
                          ? 'rgba(220,38,38,0.22)'
                          : 'rgba(217,119,6,0.18)',
                      border:
                        result.channelReputation.status === 'FAKE_UPLOADER_CHANNEL'
                          ? '1px solid rgba(248,113,113,0.5)'
                          : '1px solid rgba(251,191,36,0.45)',
                      color:
                        result.channelReputation.status === 'FAKE_UPLOADER_CHANNEL'
                          ? '#fecaca'
                          : '#fde68a',
                      fontSize: 12,
                    }}
                  >
                    <div style={{ fontWeight: 800, marginBottom: 2 }}>
                      {result.channelReputation.status === 'FAKE_UPLOADER_CHANNEL'
                        ? '🚫 FLAGGED FAKE UPLOADER CHANNEL (Account Audit)'
                        : '⚠ Suspicious Unverified Uploader Account'}
                    </div>
                    <div>{result.channelReputation.reason}</div>
                  </div>
                )}

              {result.thumbnailMatchSummary && (
                <div style={{ display: 'flex', gap: 8, fontSize: 12.5, color: '#cbd5e1' }}>
                  <Eye size={15} style={{ color: accent, flexShrink: 0, marginTop: 2 }} />
                  <div>
                    <strong style={{ color: '#f8fafc' }}>Thumbnail vs Inside-Video Check: </strong>
                    {result.thumbnailMatchSummary}
                  </div>
                </div>
              )}

              {result.webCrossCheckSummary && (
                <div style={{ display: 'flex', gap: 8, fontSize: 12.5, color: '#cbd5e1' }}>
                  <Globe size={15} style={{ color: '#38bdf8', flexShrink: 0, marginTop: 2 }} />
                  <div>
                    <strong style={{ color: '#f8fafc' }}>Web / Google Cross-Check: </strong>
                    {result.webCrossCheckSummary}
                  </div>
                </div>
              )}

              {result.commentSummary && (
                <div style={{ display: 'flex', gap: 8, fontSize: 12.5, color: '#cbd5e1' }}>
                  <MessageSquare size={15} style={{ color: '#a78bfa', flexShrink: 0, marginTop: 2 }} />
                  <div>
                    <strong style={{ color: '#f8fafc' }}>Viewer Comment Analysis: </strong>
                    {result.commentSummary}
                  </div>
                </div>
              )}

              <div style={{ display: 'flex', gap: 6, flexWrap: 'wrap' }}>
                <span style={{ fontSize: 11, fontWeight: 700, padding: '3px 9px', borderRadius: 999, background: 'rgba(56,189,248,0.16)', color: '#7dd3fc' }}>
                  {result.comments.length} Comments Analyzed
                </span>
                {result.fakeCommentCount > 0 && (
                  <span style={{ fontSize: 11, fontWeight: 700, padding: '3px 9px', borderRadius: 999, background: 'rgba(239,68,68,0.18)', color: '#fca5a5' }}>
                    ⚠ {result.fakeCommentCount} Fake Warnings
                  </span>
                )}
                {result.realCommentCount > 0 && (
                  <span style={{ fontSize: 11, fontWeight: 700, padding: '3px 9px', borderRadius: 999, background: 'rgba(22,163,74,0.18)', color: '#86efac' }}>
                    ✓ {result.realCommentCount} Positive
                  </span>
                )}
              </div>

              {result.comments.length > 0 && (
                <div>
                  <div style={{ fontSize: 12, fontWeight: 700, color: '#f8fafc', marginBottom: 6 }}>
                    Real YouTube Viewer Comments
                  </div>
                  <div style={{ maxHeight: 220, overflowY: 'auto', display: 'flex', flexDirection: 'column', gap: 6 }}>
                    {result.comments.slice(0, 12).map((c, idx) => (
                      <div
                        key={`${c.author}-${idx}`}
                        style={{
                          padding: '8px 10px',
                          borderRadius: 10,
                          background: 'rgba(15, 23, 42, 0.72)',
                          border: `1px solid ${c.flagsFake ? 'rgba(239,68,68,0.45)' : c.flagsReal ? 'rgba(22,163,74,0.35)' : 'rgba(255,255,255,0.08)'}`,
                        }}
                      >
                        <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: 2 }}>
                          <span style={{ fontSize: 11.5, fontWeight: 700, color: '#e2e8f0' }}>{c.author}</span>
                          {c.flagsFake ? (
                            <span style={{ fontSize: 10.5, fontWeight: 800, color: '#f87171' }}>⚠ Fake Flag</span>
                          ) : c.flagsReal ? (
                            <span style={{ fontSize: 10.5, fontWeight: 800, color: '#4ade80' }}>✓ Authentic</span>
                          ) : c.publishedText ? (
                            <span style={{ fontSize: 10.5, color: '#64748b' }}>{c.publishedText}</span>
                          ) : null}
                        </div>
                        <div style={{ fontSize: 12, color: '#cbd5e1', lineHeight: 1.4 }}>{c.text}</div>
                      </div>
                    ))}
                  </div>
                </div>
              )}

              <div style={{ display: 'flex', gap: 8, flexWrap: 'wrap' }}>
                <button
                  type="button"
                  onClick={() => void runVerify(true)}
                  style={{
                    flex: 1,
                    minWidth: 180,
                    minHeight: 42,
                    borderRadius: 10,
                    border: '1px solid rgba(255,255,255,0.16)',
                    background: 'rgba(255,255,255,0.06)',
                    color: '#f8fafc',
                    fontSize: 12.5,
                    fontWeight: 600,
                    display: 'flex',
                    alignItems: 'center',
                    justifyContent: 'center',
                    gap: 6,
                    cursor: 'pointer',
                    padding: '0 12px',
                  }}
                >
                  <RefreshCw size={14} /> Re-Verify Title, Thumbnail & Comments
                </button>
                {onReportFake && (
                  <button
                    type="button"
                    onClick={() => onReportFake(media)}
                    style={{
                      minHeight: 42,
                      padding: '0 14px',
                      borderRadius: 10,
                      border: isReportedFake
                        ? '1px solid rgba(251,191,36,0.45)'
                        : '1px solid rgba(248,113,113,0.45)',
                      background: isReportedFake
                        ? 'rgba(245,158,11,0.16)'
                        : 'rgba(220,38,38,0.18)',
                      color: isReportedFake ? '#fde68a' : '#fecaca',
                      fontSize: 12.5,
                      fontWeight: 700,
                      display: 'inline-flex',
                      alignItems: 'center',
                      justifyContent: 'center',
                      gap: 6,
                      cursor: 'pointer',
                    }}
                  >
                    <Flag size={14} />
                    {isReportedFake
                      ? appLanguage === 'bn'
                        ? 'রিপোর্ট করা হয়েছে ✓'
                        : 'Reported ✓'
                      : appLanguage === 'bn'
                        ? 'ফেক রিপোর্ট'
                        : 'Report Fake'}
                  </button>
                )}
              </div>
            </div>
          ) : (
            <div style={{ paddingTop: 12 }}>
              <button
                type="button"
                onClick={() => void runVerify(false)}
                style={{
                  width: '100%',
                  minHeight: 44,
                  borderRadius: 10,
                  border: '1px solid rgba(56,189,248,0.4)',
                  background: 'rgba(56,189,248,0.16)',
                  color: '#e0f2fe',
                  fontWeight: 700,
                  fontSize: 13,
                  display: 'flex',
                  alignItems: 'center',
                  justifyContent: 'center',
                  gap: 8,
                  cursor: 'pointer',
                }}
              >
                <CheckCircle2 size={16} /> Analyze Comments & Verify Real Movie Title
              </button>
            </div>
          )}
        </div>
      )}
    </div>
  );
};
