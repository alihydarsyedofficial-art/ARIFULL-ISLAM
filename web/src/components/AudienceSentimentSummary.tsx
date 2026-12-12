import React, { useMemo } from 'react';
import {
  PolarAngleAxis,
  PolarGrid,
  PolarRadiusAxis,
  Radar,
  RadarChart,
  ResponsiveContainer,
  Tooltip,
} from 'recharts';
import type {
  CommentSentimentAnalysis,
  MovieVerificationResult,
  SentimentDistribution,
} from '../types';

export interface AudienceSentimentSummaryProps {
  commentAnalysis?: CommentSentimentAnalysis | null;
  movieVerification?: MovieVerificationResult | null;
}

function deriveSentimentMetrics(
  commentAnalysis?: CommentSentimentAnalysis | null,
  movieVerification?: MovieVerificationResult | null,
): {
  distribution: SentimentDistribution;
  totalComments: number;
  accentStroke: string;
  accentFill: string;
  summaryText: string;
  recurringFeedback: string[];
  verdictLabel: string;
} | null {
  if (commentAnalysis) {
    const dist = commentAnalysis.sentimentDistribution;
    const total = Math.max(
      commentAnalysis.commentCount || 0,
      (commentAnalysis.positiveCount || 0) +
        (commentAnalysis.neutralCount || 0) +
        (commentAnalysis.negativeCount || 0),
    );
    const derivedDist: SentimentDistribution =
      total <= 0
        ? { positive: 0, neutral: 0, negative: 0 }
        : dist && dist.positive + dist.neutral + dist.negative > 0
          ? dist
          : (() => {
              const positive = Math.round(((commentAnalysis.positiveCount || 0) / total) * 100);
              const negative = Math.round(((commentAnalysis.negativeCount || 0) / total) * 100);
              return {
                positive,
                neutral: Math.max(0, 100 - positive - negative),
                negative,
              };
            })();

    const accentStroke =
      commentAnalysis.audienceVerdict === 'Popular'
        ? '#4ade80'
        : commentAnalysis.audienceVerdict === 'Avoid'
          ? '#f87171'
          : '#fbbf24';
    const accentFill =
      commentAnalysis.audienceVerdict === 'Popular'
        ? 'rgba(34, 197, 94, 0.32)'
        : commentAnalysis.audienceVerdict === 'Avoid'
          ? 'rgba(239, 68, 68, 0.30)'
          : 'rgba(245, 158, 11, 0.28)';

    return {
      distribution: derivedDist,
      totalComments: commentAnalysis.commentCount || total,
      accentStroke,
      accentFill,
      summaryText: commentAnalysis.sentimentSummary,
      recurringFeedback: commentAnalysis.recurringFeedback || [],
      verdictLabel: commentAnalysis.audienceVerdict,
    };
  }

  // Also visualize sentiment directly when movie verification already scanned viewer comments
  if (
    movieVerification &&
    movieVerification.verdict !== 'UNKNOWN' &&
    ((movieVerification.comments?.length || 0) > 0 ||
      movieVerification.realCommentCount > 0 ||
      movieVerification.fakeCommentCount > 0)
  ) {
    const pos = Math.max(0, movieVerification.realCommentCount || 0);
    const neg = Math.max(0, movieVerification.fakeCommentCount || 0);
    const total = Math.max(movieVerification.comments?.length || 0, pos + neg);
    if (total <= 0) return null;
    const positive = Math.round((pos / total) * 100);
    const negative = Math.round((neg / total) * 100);
    const neutral = Math.max(0, 100 - positive - negative);

    const verdictLabel =
      neg >= 2 || (neg > pos && movieVerification.verdict === 'NON_VERIFIED_FAKE')
        ? 'Avoid'
        : pos >= 2 && pos > neg
          ? 'Popular'
          : 'Mixed';
    const accentStroke =
      verdictLabel === 'Popular' ? '#4ade80' : verdictLabel === 'Avoid' ? '#f87171' : '#38bdf8';
    const accentFill =
      verdictLabel === 'Popular'
        ? 'rgba(34, 197, 94, 0.28)'
        : verdictLabel === 'Avoid'
          ? 'rgba(239, 68, 68, 0.28)'
          : 'rgba(56, 189, 248, 0.26)';

    return {
      distribution: { positive, neutral, negative },
      totalComments: total,
      accentStroke,
      accentFill,
      summaryText: movieVerification.commentSummary || '',
      recurringFeedback: [],
      verdictLabel,
    };
  }

  return null;
}

export const AudienceSentimentSummary: React.FC<AudienceSentimentSummaryProps> = React.memo(
  function AudienceSentimentSummary({ commentAnalysis, movieVerification }) {
    const metrics = useMemo(
      () => deriveSentimentMetrics(commentAnalysis, movieVerification),
      [commentAnalysis, movieVerification],
    );

    if (!metrics) return null;

    const hasRealComments =
      metrics.totalComments > 0 &&
      metrics.distribution.positive + metrics.distribution.neutral + metrics.distribution.negative >
        0;

    if (!hasRealComments) {
      return (
        <div
          data-testid="audience-sentiment-empty"
          onClick={(e) => e.stopPropagation()}
          style={{
            marginTop: 5,
            padding: '7px 9px',
            borderRadius: 10,
            background:
              'linear-gradient(135deg, rgba(15, 23, 42, 0.72) 0%, rgba(17, 24, 39, 0.56) 100%)',
            border: '1px solid rgba(148, 163, 184, 0.2)',
            display: 'flex',
            flexDirection: 'column',
            gap: 4,
          }}
        >
          <div
            style={{
              display: 'flex',
              alignItems: 'center',
              justifyContent: 'space-between',
              gap: 6,
            }}
          >
            <span
              style={{
                fontSize: 10.5,
                fontWeight: 800,
                letterSpacing: '0.02em',
                color: '#e2e8f0',
                textTransform: 'uppercase',
              }}
            >
              Audience Sentiment Summary
            </span>
            <span style={{ fontSize: 10, fontWeight: 700, color: '#94a3b8' }}>0 comments</span>
          </div>
          <div style={{ fontSize: 11, lineHeight: 1.38, color: '#94a3b8' }}>
            {metrics.summaryText ||
              'No public viewer comments yet. Sentiment radar will appear once viewers comment.'}
          </div>
        </div>
      );
    }

    const radarData = [
      { axis: 'Positive', score: metrics.distribution.positive, fullMark: 100 },
      { axis: 'Neutral', score: metrics.distribution.neutral, fullMark: 100 },
      { axis: 'Negative', score: metrics.distribution.negative, fullMark: 100 },
    ];

    return (
      <div
        data-testid="audience-sentiment-summary"
        onClick={(e) => e.stopPropagation()}
        style={{
          marginTop: 5,
          padding: '8px 9px',
          borderRadius: 10,
          background:
            'linear-gradient(135deg, rgba(15, 23, 42, 0.78) 0%, rgba(17, 24, 39, 0.62) 100%)',
          border: '1px solid rgba(148, 163, 184, 0.22)',
          display: 'flex',
          flexDirection: 'column',
          gap: 6,
        }}
      >
        <div
          style={{
            display: 'flex',
            alignItems: 'center',
            justifyContent: 'space-between',
            gap: 6,
          }}
        >
          <span
            style={{
              fontSize: 10.5,
              fontWeight: 800,
              letterSpacing: '0.02em',
              color: '#e2e8f0',
              textTransform: 'uppercase',
            }}
          >
            Audience Sentiment Summary
          </span>
          <span
            style={{
              fontSize: 10,
              fontWeight: 700,
              color: '#94a3b8',
            }}
          >
            {`${metrics.totalComments} comments`}
          </span>
        </div>

        <div
          style={{
            display: 'flex',
            alignItems: 'center',
            gap: 8,
          }}
        >
          <div
            style={{
              width: 118,
              height: 100,
              flexShrink: 0,
            }}
            aria-label={`Sentiment radar chart: Positive ${metrics.distribution.positive}%, Neutral ${metrics.distribution.neutral}%, Negative ${metrics.distribution.negative}%`}
          >
            <ResponsiveContainer width="100%" height="100%">
              <RadarChart cx="50%" cy="54%" outerRadius="64%" data={radarData}>
                <PolarGrid stroke="rgba(148, 163, 184, 0.28)" />
                <PolarAngleAxis
                  dataKey="axis"
                  tick={{ fill: '#cbd5e1', fontSize: 9, fontWeight: 700 }}
                />
                <PolarRadiusAxis
                  angle={90}
                  domain={[0, 100]}
                  tick={false}
                  axisLine={false}
                />
                <Tooltip
                  formatter={(value: number | string) => [`${value}%`, 'Share']}
                  contentStyle={{
                    backgroundColor: 'rgba(15, 23, 42, 0.94)',
                    border: '1px solid rgba(148, 163, 184, 0.35)',
                    borderRadius: 8,
                    fontSize: 10.5,
                    padding: '4px 7px',
                    color: '#f8fafc',
                  }}
                />
                <Radar
                  name="Sentiment"
                  dataKey="score"
                  stroke={metrics.accentStroke}
                  strokeWidth={2}
                  fill={metrics.accentFill}
                  fillOpacity={0.78}
                  isAnimationActive={false}
                />
              </RadarChart>
            </ResponsiveContainer>
          </div>

          <div
            style={{
              flex: 1,
              minWidth: 0,
              display: 'flex',
              flexDirection: 'column',
              gap: 5,
            }}
          >
            <div style={{ display: 'flex', flexWrap: 'wrap', gap: 4 }}>
              <span
                style={{
                  fontSize: 10,
                  fontWeight: 700,
                  padding: '2px 6px',
                  borderRadius: 999,
                  background: 'rgba(34, 197, 94, 0.16)',
                  border: '1px solid rgba(34, 197, 94, 0.36)',
                  color: '#86efac',
                }}
              >
                + {metrics.distribution.positive}%
              </span>
              <span
                style={{
                  fontSize: 10,
                  fontWeight: 700,
                  padding: '2px 6px',
                  borderRadius: 999,
                  background: 'rgba(148, 163, 184, 0.16)',
                  border: '1px solid rgba(148, 163, 184, 0.34)',
                  color: '#cbd5e1',
                }}
              >
                ~ {metrics.distribution.neutral}%
              </span>
              <span
                style={{
                  fontSize: 10,
                  fontWeight: 700,
                  padding: '2px 6px',
                  borderRadius: 999,
                  background: 'rgba(239, 68, 68, 0.16)',
                  border: '1px solid rgba(239, 68, 68, 0.36)',
                  color: '#fca5a5',
                }}
              >
                − {metrics.distribution.negative}%
              </span>
            </div>

            {metrics.summaryText && (
              <div
                style={{
                  fontSize: 11,
                  lineHeight: 1.36,
                  color: '#cbd5e1',
                }}
              >
                {metrics.summaryText}
              </div>
            )}
          </div>
        </div>

        {metrics.recurringFeedback.length > 0 && (
          <div style={{ display: 'flex', flexWrap: 'wrap', gap: 4 }}>
            {metrics.recurringFeedback.slice(0, 3).map((point, idx) => (
              <span
                key={idx}
                style={{
                  fontSize: 10,
                  padding: '1px 6px',
                  borderRadius: 6,
                  background: 'rgba(148, 163, 184, 0.16)',
                  color: '#e2e8f0',
                }}
              >
                • {point}
              </span>
            ))}
          </div>
        )}
      </div>
    );
  },
);
