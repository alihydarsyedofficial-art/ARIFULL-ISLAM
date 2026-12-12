import React, { useEffect, useState } from 'react';
import {
  AlertTriangle,
  CheckCircle2,
  Cloud,
  Film,
  Flag,
  History,
  Loader2,
  RefreshCw,
  Scissors,
  Sparkles,
  Tag,
  X,
} from 'lucide-react';
import type {
  AppLanguage,
  CommunityFakeReasonCode,
  MediaItem,
  MovieVerificationResult,
} from '../types';
import {
  hasUserReportedFakeVideo,
  submitCloudCommunityFakeReport,
  type CommunityReportSubmissionResult,
} from '../utils/cloudForensicRegistry';

interface CommunityFakeReportModalProps {
  item: MediaItem;
  appLanguage: AppLanguage;
  movieVerification?: MovieVerificationResult;
  onClose: () => void;
  onSubmitted: (
    item: MediaItem,
    result: CommunityReportSubmissionResult,
    reasonCode: CommunityFakeReasonCode,
    runReAuditNow: boolean,
  ) => void;
  onTriggerReAudit?: (item: MediaItem) => void;
}

interface ReasonOption {
  code: CommunityFakeReasonCode;
  enTitle: string;
  bnTitle: string;
  hiTitle: string;
  enDesc: string;
  bnDesc: string;
  hiDesc: string;
  icon: React.ReactNode;
}

const REASON_OPTIONS: ReasonOption[] = [
  {
    code: 'HERO_THUMBNAIL_MISMATCH',
    enTitle: 'Wrong Hero / Fake Thumbnail',
    bnTitle: 'ভুল হিরো / ফেক থাম্বনেইল',
    hiTitle: 'गलत हीरो / फेक थंबनेल',
    enDesc: 'Thumbnail shows a famous actor or poster that is not inside the video.',
    bnDesc: 'থাম্বনেইলে জনপ্রিয় হিরো বা পোস্টার দেওয়া কিন্তু ভিডিওর ভেতরে সে নেই।',
    hiDesc: 'थंबनेल में मशहूर हीरो या पोस्टर है जो वीडियो के अंदर नहीं है।',
    icon: <AlertTriangle size={15} />,
  },
  {
    code: 'DIFFERENT_MOVIE_INSIDE',
    enTitle: 'Different Movie Inside',
    bnTitle: 'ভেতরে অন্য মুভি চলছে',
    hiTitle: 'अंदर दूसरी मूवी चल रही है',
    enDesc: 'Title promises one movie, but a completely different movie plays.',
    bnDesc: 'টাইটেলে এক মুভির নাম, কিন্তু প্লে করলে সম্পূর্ণ অন্য মুভি দেখায়।',
    hiDesc: 'टाइटल में एक मूवी का नाम है, लेकिन अंदर दूसरी मूवी चलती है।',
    icon: <Film size={15} />,
  },
  {
    code: 'OLD_REUPLOAD',
    enTitle: 'Old Movie Re-uploaded as New',
    bnTitle: 'পুরোনো মুভি নতুন বলে রি-আপলোড',
    hiTitle: 'पुरानी मूवी को नई बताकर री-अपलोड',
    enDesc: 'An old movie disguised as a 2025/2026 brand-new release.',
    bnDesc: 'পুরোনো মুভিকে নতুন রিলিজ বা ২০২৫/২০২৬ মুভি হিসেবে চালানো হচ্ছে।',
    hiDesc: 'पुरानी मूवी को 2025/2026 की नई रिलीज बताकर अपलोड किया गया है।',
    icon: <History size={15} />,
  },
  {
    code: 'CUT_OR_FAKE_CLIP',
    enTitle: 'Cut Clip / Loop / Vlog / Trailer Edit',
    bnTitle: 'কাটছাঁট / লুপ / ভুয়া ক্লিপ বা ভ্লগ',
    hiTitle: 'कट क्लिप / लूप / फेक वीडियो या व्लॉग',
    enDesc: 'Not a full real movie — edited clips, looping scenes, or reaction vlog.',
    bnDesc: 'পূর্ণ মুভি নয় — কাটা ক্লিপ, বারবার লুপ, ট্রেইলার এডিট বা ভ্লগ ভিডিও।',
    hiDesc: 'पूरी मूवी नहीं — कटी क्लिप, लूप सीन या रिएक्शन व्लॉग है।',
    icon: <Scissors size={15} />,
  },
  {
    code: 'CLICKBAIT_TITLE',
    enTitle: 'Fake / Clickbait Title',
    bnTitle: 'ক্লিকবেইট বা ভুয়া টাইটেল',
    hiTitle: 'क्लिकबेट या फेक टाइटल',
    enDesc: 'Misleading movie name, fake dubbing claim, or spam tags.',
    bnDesc: 'বিভ্রান্তিকর মুভির নাম, ভুয়া ডাবিং দাবি বা স্প্যাম টাইটেল।',
    hiDesc: 'भ्रामक मूवी नाम, फेक डबिंग दावा या स्पैम टाइटल।',
    icon: <Tag size={15} />,
  },
];

export const CommunityFakeReportModal: React.FC<CommunityFakeReportModalProps> = ({
  item,
  appLanguage,
  movieVerification,
  onClose,
  onSubmitted,
  onTriggerReAudit,
}) => {
  const [selectedReason, setSelectedReason] =
    useState<CommunityFakeReasonCode>('HERO_THUMBNAIL_MISMATCH');
  const [note, setNote] = useState('');
  const [runReAudit, setRunReAudit] = useState(true);
  const [checkingExisting, setCheckingExisting] = useState(true);
  const [alreadyReported, setAlreadyReported] = useState(false);
  const [submitting, setSubmitting] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [submittedResult, setSubmittedResult] = useState<CommunityReportSubmissionResult | null>(
    null,
  );

  const isBn = appLanguage === 'bn';
  const isHi = appLanguage === 'hi';

  useEffect(() => {
    let active = true;
    setCheckingExisting(true);
    void hasUserReportedFakeVideo(item.id)
      .then((reported) => {
        if (active) setAlreadyReported(reported);
      })
      .finally(() => {
        if (active) setCheckingExisting(false);
      });
    return () => {
      active = false;
    };
  }, [item.id]);

  useEffect(() => {
    const onKeyDown = (e: KeyboardEvent) => {
      if (e.key === 'Escape') onClose();
    };
    window.addEventListener('keydown', onKeyDown);
    return () => window.removeEventListener('keydown', onKeyDown);
  }, [onClose]);

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    if (submitting) return;
    setSubmitting(true);
    setError(null);
    try {
      const res = await submitCloudCommunityFakeReport({
        videoId: item.id,
        videoTitle: item.title,
        channelName: item.channel,
        channelId: movieVerification?.channelId,
        reasonCode: selectedReason,
        note: note.trim(),
      });
      if (!res.ok) {
        setError(
          res.error ||
            (isBn
              ? 'রিপোর্ট সাবমিট করা যায়নি। আবার চেষ্টা করুন।'
              : 'Could not submit report. Please try again.'),
        );
        return;
      }
      setSubmittedResult(res);
      setAlreadyReported(true);
      onSubmitted(item, res, selectedReason, runReAudit || res.communityFlagged);
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Failed to submit report.');
    } finally {
      setSubmitting(false);
    }
  };

  const titleText = isBn
    ? 'ফেক মুভি / চ্যানেল রিপোর্ট করুন'
    : isHi
      ? 'फेक मूवी / चैनल रिपोर्ट करें'
      : 'Report Fake Movie / Channel';

  const subtitleText = isBn
    ? 'কোনো সাইন-ইন ছাড়াই রিপোর্ট করুন — এটি লোকাল ও গ্লোবাল ফেক ডিটেকশন আপডেট করবে।'
    : isHi
      ? 'बिना साइन-इन किए रिपोर्ट करें — यह तुरंत फेक डिटेक्शन को अपडेट करेगा।'
      : 'No sign-in required — flags this upload instantly and triggers fresh AI forensic verification.';

  const existingCount = movieVerification?.communityFakeReports || 0;

  return (
    <div
      className="drawer-backdrop"
      style={{
        alignItems: 'center',
        justifyContent: 'center',
        zIndex: 1200,
        padding: 12,
      }}
      onClick={onClose}
      role="dialog"
      aria-modal="true"
      aria-label={titleText}
    >
      <div
        style={{
          width: 'min(480px, 95vw)',
          maxHeight: '90vh',
          overflowY: 'auto',
          background: 'var(--surface, #111622)',
          border: '1px solid rgba(248, 113, 113, 0.35)',
          borderRadius: 18,
          padding: 18,
          display: 'flex',
          flexDirection: 'column',
          gap: 14,
          boxShadow: '0 20px 55px rgba(0, 0, 0, 0.65)',
          color: '#f8fafc',
        }}
        onClick={(e) => e.stopPropagation()}
      >
        <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'flex-start', gap: 10 }}>
          <div style={{ display: 'flex', alignItems: 'center', gap: 10 }}>
            <div
              style={{
                width: 36,
                height: 36,
                borderRadius: 11,
                background: 'rgba(220, 38, 38, 0.2)',
                border: '1px solid rgba(248, 113, 113, 0.45)',
                color: '#f87171',
                display: 'flex',
                alignItems: 'center',
                justifyContent: 'center',
                flexShrink: 0,
              }}
            >
              <Flag size={18} />
            </div>
            <div>
              <div style={{ fontWeight: 800, fontSize: 15.5, lineHeight: 1.25 }}>{titleText}</div>
              <div style={{ fontSize: 11.5, color: '#94a3b8', marginTop: 2 }}>{subtitleText}</div>
            </div>
          </div>
          <button
            type="button"
            className="mini-btn"
            onClick={onClose}
            aria-label="Close report modal"
            style={{ minWidth: 36, minHeight: 36, justifyContent: 'center' }}
          >
            <X size={15} />
          </button>
        </div>

        <div
          style={{
            display: 'flex',
            gap: 10,
            padding: 10,
            borderRadius: 12,
            background: 'rgba(15, 23, 42, 0.7)',
            border: '1px solid rgba(255, 255, 255, 0.08)',
            alignItems: 'center',
          }}
        >
          <img
            src={item.thumbnailUrl}
            alt={item.title}
            style={{
              width: 84,
              height: 48,
              objectFit: 'cover',
              borderRadius: 8,
              flexShrink: 0,
              background: '#0f172a',
            }}
          />
          <div style={{ minWidth: 0, flex: 1 }}>
            <div
              style={{
                fontSize: 12.5,
                fontWeight: 700,
                color: '#f8fafc',
                display: '-webkit-box',
                WebkitLineClamp: 2,
                WebkitBoxOrient: 'vertical',
                overflow: 'hidden',
              }}
            >
              {item.title}
            </div>
            <div
              style={{
                fontSize: 11,
                color: '#94a3b8',
                marginTop: 2,
                display: 'flex',
                alignItems: 'center',
                gap: 6,
                flexWrap: 'wrap',
              }}
            >
              <span>{item.channel}</span>
              {existingCount > 0 && (
                <span
                  style={{
                    fontSize: 10,
                    fontWeight: 800,
                    padding: '1px 6px',
                    borderRadius: 999,
                    background: 'rgba(220, 38, 38, 0.25)',
                    color: '#fca5a5',
                  }}
                >
                  🚩 {existingCount} {existingCount === 1 ? 'Report' : 'Reports'}
                </span>
              )}
              {movieVerification?.fromCloudCache && (
                <span
                  style={{
                    fontSize: 10,
                    fontWeight: 700,
                    padding: '1px 6px',
                    borderRadius: 999,
                    background: 'rgba(56, 189, 248, 0.16)',
                    color: '#7dd3fc',
                    display: 'inline-flex',
                    alignItems: 'center',
                    gap: 3,
                  }}
                >
                  <Cloud size={10} /> Cloud
                </span>
              )}
            </div>
          </div>
        </div>

        {checkingExisting ? (
          <div
            style={{
              padding: '22px 0',
              display: 'flex',
              alignItems: 'center',
              justifyContent: 'center',
              gap: 8,
              color: '#cbd5e1',
              fontSize: 13,
            }}
          >
            <Loader2 size={16} className="spin" />
            <span>{isBn ? 'রিপোর্ট স্ট্যাটাস যাচাই হচ্ছে…' : 'Checking report status…'}</span>
          </div>
        ) : submittedResult || alreadyReported ? (
          <div
            style={{
              display: 'flex',
              flexDirection: 'column',
              gap: 12,
              padding: 14,
              borderRadius: 12,
              background: 'rgba(22, 163, 74, 0.14)',
              border: '1px solid rgba(74, 222, 128, 0.35)',
            }}
          >
            <div style={{ display: 'flex', alignItems: 'center', gap: 8, color: '#4ade80', fontWeight: 800, fontSize: 14 }}>
              <CheckCircle2 size={18} />
              <span>
                {submittedResult?.alreadyReported || (!submittedResult && alreadyReported)
                  ? isBn
                    ? 'আপনি ইতিমধ্যেই এই ভিডিওটি ফেক হিসেবে রিপোর্ট করেছেন'
                    : 'You already reported this video as fake'
                  : isBn
                    ? 'ধন্যবাদ! আপনার ফেক রিপোর্ট সফলভাবে সংরক্ষিত হয়েছে'
                    : 'Fake report recorded successfully'}
              </span>
            </div>
            <div style={{ fontSize: 12.5, color: '#cbd5e1', lineHeight: 1.5 }}>
              {submittedResult ? (
                <>
                  {isBn
                    ? `মোট রিপোর্ট: ${submittedResult.communityFakeReports} টি।`
                    : `Total reports recorded: ${submittedResult.communityFakeReports}.`}{' '}
                  {submittedResult.communityFlagged
                    ? isBn
                      ? '৩+ রিপোর্ট হওয়ায় ভিডিওটি Community Flagged হয়েছে এবং নতুন করে AI ফরেনসিক রি-অডিট চালু হয়েছে।'
                      : 'Reached 3+ reports — marked Community Flagged and triggered automatic AI forensic re-audit.'
                    : runReAudit
                      ? isBn
                        ? 'সাথে সাথে নতুন AI ফরেনসিক রি-অডিট চালু করা হয়েছে।'
                        : 'A fresh AI forensic re-audit has been started for this video.'
                      : ''}
                </>
              ) : isBn ? (
                'স্প্যাম প্রতিরোধে প্রতিটি ডিভাইস থেকে একটি ভিডিওতে সর্বোচ্চ ১ বার রিপোর্ট করা যায়। চাইলে নিচের বাটনে ট্যাপ করে আবার AI ফরেনসিক যাচাই চালাতে পারেন।'
              ) : (
                'One report per video is allowed on this device to prevent spam. You can still run a fresh AI forensic re-audit below.'
              )}
            </div>
            <div style={{ display: 'flex', gap: 8, flexWrap: 'wrap', marginTop: 2 }}>
              {onTriggerReAudit && (
                <button
                  type="button"
                  className="icon-btn primary"
                  onClick={() => {
                    onTriggerReAudit(item);
                    onClose();
                  }}
                  style={{ flex: 1, minHeight: 42, justifyContent: 'center' }}
                >
                  <RefreshCw size={14} />{' '}
                  {isBn ? 'এখনই AI রি-অডিট চালান' : 'Run Fresh AI Re-Audit'}
                </button>
              )}
              <button
                type="button"
                className="icon-btn"
                onClick={onClose}
                style={{ minHeight: 42, padding: '0 16px', justifyContent: 'center' }}
              >
                {isBn ? 'বন্ধ করুন' : 'Close'}
              </button>
            </div>
          </div>
        ) : (
          <form onSubmit={(e) => void handleSubmit(e)} style={{ display: 'flex', flexDirection: 'column', gap: 12 }}>
            <div style={{ fontSize: 12, fontWeight: 700, color: '#cbd5e1' }}>
              {isBn
                ? 'কেন এটি ফেক মনে হচ্ছে? একটি কারণ বেছে নিন:'
                : isHi
                  ? 'यह वीडियो फेक क्यों लग रहा है? एक कारण चुनें:'
                  : 'Why is this movie fake? Select a reason:'}
            </div>

            <div style={{ display: 'flex', flexDirection: 'column', gap: 7 }}>
              {REASON_OPTIONS.map((opt) => {
                const active = selectedReason === opt.code;
                const label = isBn ? opt.bnTitle : isHi ? opt.hiTitle : opt.enTitle;
                const desc = isBn ? opt.bnDesc : isHi ? opt.hiDesc : opt.enDesc;
                return (
                  <button
                    key={opt.code}
                    type="button"
                    onClick={() => setSelectedReason(opt.code)}
                    style={{
                      display: 'flex',
                      alignItems: 'flex-start',
                      gap: 10,
                      textAlign: 'left',
                      padding: '10px 12px',
                      borderRadius: 12,
                      border: active
                        ? '1px solid rgba(248, 113, 113, 0.75)'
                        : '1px solid rgba(255, 255, 255, 0.1)',
                      background: active ? 'rgba(220, 38, 38, 0.18)' : 'rgba(15, 23, 42, 0.55)',
                      color: '#f8fafc',
                      cursor: 'pointer',
                      minHeight: 48,
                    }}
                  >
                    <span
                      style={{
                        color: active ? '#f87171' : '#94a3b8',
                        marginTop: 2,
                        flexShrink: 0,
                      }}
                    >
                      {opt.icon}
                    </span>
                    <span style={{ flex: 1, minWidth: 0 }}>
                      <span style={{ display: 'block', fontSize: 13, fontWeight: 700 }}>
                        {label}
                      </span>
                      <span style={{ display: 'block', fontSize: 11.5, color: '#94a3b8', marginTop: 1 }}>
                        {desc}
                      </span>
                    </span>
                  </button>
                );
              })}
            </div>

            <div>
              <div
                style={{
                  display: 'flex',
                  justifyContent: 'space-between',
                  alignItems: 'center',
                  marginBottom: 4,
                  fontSize: 11.5,
                  color: '#94a3b8',
                }}
              >
                <label htmlFor="fake-report-note">
                  {isBn
                    ? 'অতিরিক্ত নোট (ঐচ্ছিক — যেমন আসল মুভির নাম)'
                    : 'Optional note (e.g. actual movie inside)'}
                </label>
                <span>{note.length}/300</span>
              </div>
              <textarea
                id="fake-report-note"
                value={note}
                onChange={(e) => setNote(e.target.value.slice(0, 300))}
                rows={2}
                placeholder={
                  isBn
                    ? 'যেমন: থাম্বনেইলে পুষ্পা ২ দেওয়া কিন্তু ভেতরে পুরোনো অন্য মুভি...'
                    : 'e.g. Thumbnail shows Pushpa 2 but video plays a 2016 movie...'
                }
                style={{
                  width: '100%',
                  boxSizing: 'border-box',
                  borderRadius: 10,
                  border: '1px solid rgba(255, 255, 255, 0.14)',
                  background: 'rgba(15, 23, 42, 0.85)',
                  color: '#f8fafc',
                  padding: '9px 11px',
                  fontSize: 12.5,
                  resize: 'vertical',
                  fontFamily: 'inherit',
                }}
              />
            </div>

            <label
              style={{
                display: 'flex',
                alignItems: 'center',
                gap: 8,
                fontSize: 12,
                color: '#cbd5e1',
                cursor: 'pointer',
                userSelect: 'none',
              }}
            >
              <input
                type="checkbox"
                checked={runReAudit}
                onChange={(e) => setRunReAudit(e.target.checked)}
                style={{ accentColor: '#ef4444', width: 16, height: 16 }}
              />
              <Sparkles size={13} style={{ color: '#38bdf8', flexShrink: 0 }} />
              <span>
                {isBn
                  ? 'রিপোর্টের পর সাথে সাথে নতুন AI ফরেনসিক রি-অডিট চালান'
                  : 'Immediately run fresh AI forensic re-audit after reporting'}
              </span>
            </label>

            {error && (
              <div
                style={{
                  padding: '8px 10px',
                  borderRadius: 10,
                  background: 'rgba(220, 38, 38, 0.18)',
                  border: '1px solid rgba(248, 113, 113, 0.45)',
                  color: '#fecaca',
                  fontSize: 12,
                }}
              >
                {error}
              </div>
            )}

            <div style={{ display: 'flex', gap: 8, justifyContent: 'flex-end', marginTop: 2 }}>
              <button
                type="button"
                className="icon-btn"
                onClick={onClose}
                disabled={submitting}
                style={{ minHeight: 44, padding: '0 16px' }}
              >
                {isBn ? 'বাতিল' : 'Cancel'}
              </button>
              <button
                type="submit"
                disabled={submitting}
                style={{
                  minHeight: 44,
                  padding: '0 18px',
                  borderRadius: 11,
                  border: '1px solid rgba(248, 113, 113, 0.55)',
                  background: 'linear-gradient(135deg, #dc2626, #b91c1c)',
                  color: '#ffffff',
                  fontWeight: 800,
                  fontSize: 13,
                  display: 'inline-flex',
                  alignItems: 'center',
                  justifyContent: 'center',
                  gap: 7,
                  cursor: submitting ? 'wait' : 'pointer',
                }}
              >
                {submitting ? <Loader2 size={15} className="spin" /> : <Flag size={15} />}
                <span>
                  {submitting
                    ? isBn
                      ? 'সাবমিট হচ্ছে…'
                      : 'Submitting…'
                    : isBn
                      ? 'ফেক রিপোর্ট সাবমিট করুন'
                      : 'Submit Fake Report'}
                </span>
              </button>
            </div>
          </form>
        )}
      </div>
    </div>
  );
};
