import React from 'react';
import {
  CheckCircle2,
  Clock,
  Download,
  Pause,
  Play,
  RefreshCw,
  Trash2,
  X,
  AlertCircle,
} from 'lucide-react';
import type { AppLanguage, DownloadQueueTask, MediaItem } from '../types';
import { t } from '../utils/i18n';
import { formatBytes } from '../utils/offlineDb';

interface ActiveDownloadMiniBarProps {
  tasks: DownloadQueueTask[];
  language: AppLanguage;
  onOpenQueue: () => void;
  onPause: (taskId: string) => void;
  onResume: (taskId: string) => void;
  onCancel: (taskId: string) => void;
}

export const ActiveDownloadMiniBar: React.FC<ActiveDownloadMiniBarProps> = ({
  tasks,
  language,
  onOpenQueue,
  onPause,
  onResume,
  onCancel,
}) => {
  const activeTasks = tasks.filter(
    (task) =>
      task.status === 'DOWNLOADING' ||
      task.status === 'QUEUED' ||
      task.status === 'PAUSED',
  );
  if (!activeTasks.length) return null;

  const primary =
    activeTasks.find((task) => task.status === 'DOWNLOADING') ??
    activeTasks.find((task) => task.status === 'PAUSED') ??
    activeTasks[0];
  const extraCount = activeTasks.length - 1;
  const isPaused = primary.status === 'PAUSED';
  const isDownloading = primary.status === 'DOWNLOADING';
  const pct = Math.min(100, Math.max(0, Math.round(primary.progressPercent || 0)));

  const byteSummary =
    primary.downloadedBytes > 0
      ? primary.totalBytes > 0
        ? `${formatBytes(primary.downloadedBytes)} / ${formatBytes(primary.totalBytes)} (${pct}%)`
        : `${formatBytes(primary.downloadedBytes)}`
      : primary.statusMessage || (isPaused ? 'Paused' : 'Preparing…');

  return (
    <div
      className="dl-mini-bar"
      role="region"
      aria-label={t(language, 'downloadQueueTitle')}
      data-testid="active_download_mini_bar"
    >
      <div className="dl-mini-bar-main" onClick={onOpenQueue} role="button" tabIndex={0} onKeyDown={(e) => {
        if (e.key === 'Enter' || e.key === ' ') {
          e.preventDefault();
          onOpenQueue();
        }
      }}>
        <div className="dl-mini-bar-row">
          <span className={`dl-format-pill ${primary.format}`}>
            {primary.format.toUpperCase()}
          </span>
          <span className="dl-mini-bar-title" title={primary.item.title}>
            {primary.item.title}
          </span>
          {extraCount > 0 && (
            <span className="dl-extra-pill">+{extraCount}</span>
          )}
        </div>
        <div className="dl-mini-bar-meta">
          <span>{byteSummary}</span>
          {isDownloading && primary.speedBytesPerSec > 0 && (
            <span> • {formatBytes(primary.speedBytesPerSec)}/s</span>
          )}
        </div>
        <div
          className="dl-progress-track"
          role="progressbar"
          aria-valuemin={0}
          aria-valuemax={100}
          aria-valuenow={pct}
        >
          <div
            className={`dl-progress-fill ${primary.status.toLowerCase()}${
              isDownloading && pct === 0 ? ' indeterminate' : ''
            }`}
            style={{ width: `${Math.max(isDownloading && pct === 0 ? 18 : pct, 0)}%` }}
          />
        </div>
      </div>

      <div className="dl-mini-bar-actions">
        {isDownloading && (
          <button
            type="button"
            className="dl-icon-btn"
            onClick={() => onPause(primary.taskId)}
            aria-label={t(language, 'downloadPause')}
            title={t(language, 'downloadPause')}
            data-testid={`mini_pause_${primary.taskId}`}
          >
            <Pause size={15} />
          </button>
        )}
        {isPaused && (
          <button
            type="button"
            className="dl-icon-btn primary"
            onClick={() => onResume(primary.taskId)}
            aria-label={t(language, 'downloadResume')}
            title={t(language, 'downloadResume')}
            data-testid={`mini_resume_${primary.taskId}`}
          >
            <Play size={15} />
          </button>
        )}
        <button
          type="button"
          className="dl-icon-btn danger"
          onClick={() => onCancel(primary.taskId)}
          aria-label={t(language, 'downloadCancel')}
          title={t(language, 'downloadCancel')}
          data-testid={`mini_cancel_${primary.taskId}`}
        >
          <X size={15} />
        </button>
      </div>
    </div>
  );
};

interface DownloadQueuePanelProps {
  tasks: DownloadQueueTask[];
  language: AppLanguage;
  onPause: (taskId: string) => void;
  onResume: (taskId: string) => void;
  onRetry: (taskId: string) => void;
  onCancel: (taskId: string) => void;
  onClearDone: () => void;
  onPlayCompleted: (media: MediaItem) => void;
}

export const DownloadQueuePanel: React.FC<DownloadQueuePanelProps> = ({
  tasks,
  language,
  onPause,
  onResume,
  onRetry,
  onCancel,
  onClearDone,
  onPlayCompleted,
}) => {
  const [fmtFilter, setFmtFilter] = React.useState<'ALL' | 'MP4' | 'MP3'>('ALL');
  if (!tasks.length) return null;

  const visibleTasks =
    fmtFilter === 'ALL'
      ? tasks
      : tasks.filter((task) => String(task.format || '').toUpperCase() === fmtFilter);

  const hasTerminal = tasks.some(
    (task) =>
      task.status === 'COMPLETED' ||
      task.status === 'FAILED' ||
      task.status === 'CANCELLED',
  );

  return (
    <section
      className="dl-queue-panel"
      aria-label={t(language, 'downloadQueueTitle')}
      data-testid="download_queue_panel"
    >
      <div className="dl-queue-header">
        <div className="dl-queue-title-wrap">
          <Download size={16} />
          <h3>
            {t(language, 'downloadQueueTitle')} ({tasks.length})
          </h3>
        </div>
        {hasTerminal && (
          <button
            type="button"
            className="mini-btn"
            onClick={onClearDone}
            data-testid="download_queue_clear_done"
          >
            <Trash2 size={12} /> {t(language, 'downloadClearDone')}
          </button>
        )}
      </div>

      <div className="chip-row" style={{ marginBottom: 8 }}>
        {(['ALL', 'MP4', 'MP3'] as const).map((fmt) => (
          <button
            key={fmt}
            type="button"
            className={`chip ${fmtFilter === fmt ? 'selected' : ''}`}
            onClick={() => setFmtFilter(fmt)}
            data-testid={`dl_fmt_filter_${fmt.toLowerCase()}`}
          >
            {fmt}
          </button>
        ))}
      </div>

      <div className="dl-queue-list">
        {visibleTasks.map((task) => {
          const pct = Math.min(100, Math.max(0, Math.round(task.progressPercent || 0)));
          const isDownloading = task.status === 'DOWNLOADING';
          const isPaused = task.status === 'PAUSED';
          const isQueued = task.status === 'QUEUED';
          const isCompleted = task.status === 'COMPLETED';
          const isFailed = task.status === 'FAILED' || task.status === 'CANCELLED';

          const progressDetail =
            task.downloadedBytes > 0
              ? task.totalBytes > 0
                ? `${formatBytes(task.downloadedBytes)} / ${formatBytes(task.totalBytes)} (${pct}%)`
                : `${formatBytes(task.downloadedBytes)}`
              : isCompleted
                ? '100%'
                : isQueued
                  ? 'Waiting for slot…'
                  : 'Connecting…';

          return (
            <article
              key={task.taskId}
              className={`dl-task-card status-${task.status.toLowerCase()}`}
              data-testid={`download_task_${task.taskId}`}
            >
              <div className="dl-task-top">
                {task.item.thumbnailUrl ? (
                  <img
                    src={task.item.thumbnailUrl}
                    alt={task.item.title}
                    className="dl-task-thumb"
                    loading="lazy"
                  />
                ) : (
                  <div className="dl-task-thumb placeholder">
                    <Download size={16} />
                  </div>
                )}

                <div className="dl-task-info">
                  <div className="dl-task-title" title={task.item.title}>
                    {task.item.title}
                  </div>
                  <div className="dl-task-badges">
                    <span className={`dl-format-pill ${task.format}`}>
                      {task.format.toUpperCase()} • {task.qualityLabel}
                    </span>
                    <span className={`dl-status-pill status-${task.status.toLowerCase()}`}>
                      {isCompleted && <CheckCircle2 size={11} />}
                      {isFailed && <AlertCircle size={11} />}
                      {isQueued && <Clock size={11} />}
                      {task.status}
                    </span>
                  </div>
                  <div className="dl-task-status-text">
                    <span>{progressDetail}</span>
                    {isDownloading && task.speedBytesPerSec > 0 && (
                      <span> • {formatBytes(task.speedBytesPerSec)}/s</span>
                    )}
                    {task.statusMessage && (
                      <span className="dl-task-submsg"> — {task.statusMessage}</span>
                    )}
                  </div>
                </div>

                <div className="dl-task-actions">
                  {isDownloading && (
                    <button
                      type="button"
                      className="dl-action-btn"
                      onClick={() => onPause(task.taskId)}
                      aria-label={t(language, 'downloadPause')}
                      title={t(language, 'downloadPause')}
                      data-testid={`download_pause_${task.taskId}`}
                    >
                      <Pause size={14} /> <span>{t(language, 'downloadPause')}</span>
                    </button>
                  )}
                  {isPaused && (
                    <button
                      type="button"
                      className="dl-action-btn primary"
                      onClick={() => onResume(task.taskId)}
                      aria-label={t(language, 'downloadResume')}
                      title={t(language, 'downloadResume')}
                      data-testid={`download_resume_${task.taskId}`}
                    >
                      <Play size={14} /> <span>{t(language, 'downloadResume')}</span>
                    </button>
                  )}
                  {isFailed && (
                    <button
                      type="button"
                      className="dl-action-btn primary"
                      onClick={() => onRetry(task.taskId)}
                      aria-label={t(language, 'downloadRetry')}
                      title={t(language, 'downloadRetry')}
                      data-testid={`download_retry_${task.taskId}`}
                    >
                      <RefreshCw size={14} /> <span>{t(language, 'downloadRetry')}</span>
                    </button>
                  )}
                  {isCompleted && task.completedMedia && (
                    <button
                      type="button"
                      className="dl-action-btn primary"
                      onClick={() => onPlayCompleted(task.completedMedia!)}
                      aria-label={`Play ${task.item.title}`}
                      data-testid={`download_play_${task.taskId}`}
                    >
                      <Play size={14} /> <span>Play</span>
                    </button>
                  )}
                  <button
                    type="button"
                    className="dl-action-btn danger"
                    onClick={() => onCancel(task.taskId)}
                    aria-label={t(language, 'downloadCancel')}
                    title={isCompleted || isFailed ? 'Dismiss' : t(language, 'downloadCancel')}
                    data-testid={`download_cancel_${task.taskId}`}
                  >
                    <X size={14} />
                  </button>
                </div>
              </div>

              {(isDownloading || isPaused || isQueued) && (
                <div
                  className="dl-progress-track"
                  role="progressbar"
                  aria-valuemin={0}
                  aria-valuemax={100}
                  aria-valuenow={pct}
                >
                  <div
                    className={`dl-progress-fill ${task.status.toLowerCase()}${
                      isDownloading && pct === 0 ? ' indeterminate' : ''
                    }`}
                    style={{
                      width: `${isDownloading && pct === 0 ? 22 : pct}%`,
                    }}
                  />
                </div>
              )}
            </article>
          );
        })}
      </div>
    </section>
  );
};
