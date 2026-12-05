export interface SentinelRectLike {
  top: number;
  bottom: number;
  width: number;
  height: number;
}

export interface SentinelElementLike {
  readonly isConnected: boolean;
  getBoundingClientRect(): SentinelRectLike;
}

export interface IntersectionEntryLike {
  readonly isIntersecting: boolean;
  readonly target?: unknown;
}

export interface IntersectionObserverLike {
  observe(target: SentinelElementLike): void;
  unobserve(target: SentinelElementLike): void;
  disconnect(): void;
}

export type IntersectionObserverFactory = (
  callback: (entries: ReadonlyArray<IntersectionEntryLike>) => void,
  options: { root: null; rootMargin: string; threshold: number },
) => IntersectionObserverLike;

export interface FeedSentinelSyncState {
  enabled: boolean;
  sessionId: number;
  page: number;
  isLoadingInitial: boolean;
  isLoadingMore: boolean;
  hasMore: boolean;
  consecutiveEmptyLoads: number;
}

export interface FeedSentinelTriggerPayload {
  expectedSessionId: number;
  expectedPage: number;
}

export type TimerHandle = ReturnType<typeof globalThis.setTimeout>;

export interface FeedSentinelControllerOptions {
  onTriggerLoad: (payload: FeedSentinelTriggerPayload) => void | Promise<void>;
  rootMarginPx?: number;
  debounceMs?: number;
  postLoadCheckDelayMs?: number;
  zoneSwitchSettleMs?: number;
  minAutoTriggerIntervalMs?: number;
  maxConsecutiveEmptyLoads?: number;
  createObserver?: IntersectionObserverFactory;
  now?: () => number;
  getViewportHeight?: () => number;
  setTimer?: (fn: () => void, ms: number) => TimerHandle;
  clearTimer?: (id: TimerHandle) => void;
}

const DEFAULT_SYNC_STATE: FeedSentinelSyncState = {
  enabled: false,
  sessionId: 0,
  page: 0,
  isLoadingInitial: false,
  isLoadingMore: false,
  hasMore: false,
  consecutiveEmptyLoads: 0,
};

/**
 * Ref-based IntersectionObserver sentinel controller for infinite scroll feeds.
 *
 * Guarantees:
 * - Single observer instance attached directly via callback ref (no stale DOM observers).
 * - Synchronous teardown on rapid zone switches (`beginTransition`) so abandoned sessions
 *   cannot fire delayed pagination callbacks.
 * - Debounced, cooldown-paced triggers synchronized to `(sessionId, page)` with an in-flight
 *   deduplication lock so duplicate loads for the same page cannot fire concurrently.
 */
export class FeedSentinelController {
  private readonly onTriggerLoad: (payload: FeedSentinelTriggerPayload) => void | Promise<void>;
  private readonly rootMarginPx: number;
  private readonly debounceMs: number;
  private readonly postLoadCheckDelayMs: number;
  private readonly zoneSwitchSettleMs: number;
  private readonly minAutoTriggerIntervalMs: number;
  private readonly maxConsecutiveEmptyLoads: number;
  private readonly createObserver: IntersectionObserverFactory | null;
  private readonly now: () => number;
  private readonly getViewportHeight: () => number;
  private readonly setTimer: (fn: () => void, ms: number) => TimerHandle;
  private readonly clearTimer: (id: TimerHandle) => void;

  private sentinel: SentinelElementLike | null = null;
  private observer: IntersectionObserverLike | null = null;
  private observedSentinel: SentinelElementLike | null = null;
  private observerSessionId = 0;

  private debounceTimer: TimerHandle | null = null;
  private pendingTriggerKey: string | null = null;
  private inFlightTriggerKey: string | null = null;

  private isIntersecting = false;
  private settleUntil = 0;
  private lastAutoTriggerAt = 0;
  private disposed = false;

  private state: FeedSentinelSyncState = { ...DEFAULT_SYNC_STATE };

  constructor(options: FeedSentinelControllerOptions) {
    this.onTriggerLoad = options.onTriggerLoad;
    this.rootMarginPx = options.rootMarginPx ?? 420;
    this.debounceMs = options.debounceMs ?? 150;
    this.postLoadCheckDelayMs = options.postLoadCheckDelayMs ?? 180;
    this.zoneSwitchSettleMs = options.zoneSwitchSettleMs ?? 280;
    this.minAutoTriggerIntervalMs = options.minAutoTriggerIntervalMs ?? 300;
    this.maxConsecutiveEmptyLoads = options.maxConsecutiveEmptyLoads ?? 3;
    this.now = options.now ?? (() => Date.now());
    this.getViewportHeight =
      options.getViewportHeight ??
      (() => (typeof window !== 'undefined' ? window.innerHeight : 900));
    this.setTimer =
      options.setTimer ?? ((fn, ms) => globalThis.setTimeout(fn, ms));
    this.clearTimer =
      options.clearTimer ?? ((id) => globalThis.clearTimeout(id));

    if (options.createObserver) {
      this.createObserver = options.createObserver;
    } else if (typeof IntersectionObserver !== 'undefined') {
      this.createObserver = (cb, opts) =>
        new IntersectionObserver(
          (entries) => cb(entries),
          opts,
        ) as unknown as IntersectionObserverLike;
    } else {
      this.createObserver = null;
    }
  }

  /**
   * Callback ref target for the sentinel DOM node. Detaches the old node cleanly
   * and binds the live observer to the new node if the current session is active.
   */
  public attachSentinel(node: SentinelElementLike | null): void {
    if (this.disposed) return;
    if (this.sentinel === node) return;

    if (this.observedSentinel && this.observer) {
      try {
        this.observer.unobserve(this.observedSentinel);
      } catch {
        // ignore already-disconnected observer
      }
      this.observedSentinel = null;
    }

    this.sentinel = node;
    this.isIntersecting = false;
    this.cancelPendingTrigger();

    if (this.canObserveCurrentState()) {
      this.ensureObserverBound();
    } else {
      this.disconnectObserver();
    }
  }

  /**
   * Synchronously called when switching zones, refreshing, or starting a new search.
   * Immediately severs any active observer and invalidates queued debounce timers
   * before React even flushes the state update.
   */
  public beginTransition(nextSessionId: number, settleMs = this.zoneSwitchSettleMs): void {
    if (this.disposed) return;
    this.disconnectObserver();
    this.cancelPendingTrigger();
    this.isIntersecting = false;
    this.inFlightTriggerKey = null;
    this.settleUntil = this.now() + Math.max(0, settleMs);
    this.state = {
      ...this.state,
      sessionId: nextSessionId,
      page: 0,
      isLoadingInitial: true,
      isLoadingMore: false,
      consecutiveEmptyLoads: 0,
    };
  }

  /**
   * Cancels any queued auto-trigger when the user clicks the manual Load More button.
   */
  public markManualTrigger(): void {
    this.cancelPendingTrigger();
    this.lastAutoTriggerAt = this.now();
  }

  /**
   * Synchronizes React state into the controller without tearing down an already-bound
   * observer for the same `(sessionId, sentinel)` pair.
   */
  public syncState(next: FeedSentinelSyncState): void {
    if (this.disposed) return;
    const prev = this.state;
    this.state = { ...next };

    const sessionChanged = next.sessionId !== prev.sessionId;
    if (sessionChanged) {
      this.disconnectObserver();
      this.cancelPendingTrigger();
      this.isIntersecting = false;
      this.inFlightTriggerKey = null;
    }

    if (!this.canObserveCurrentState()) {
      this.disconnectObserver();
      this.cancelPendingTrigger();
      return;
    }

    this.ensureObserverBound();

    const settledAfterLoad =
      !next.isLoadingInitial &&
      !next.isLoadingMore &&
      (prev.isLoadingInitial || prev.isLoadingMore || prev.page !== next.page || sessionChanged);

    if (settledAfterLoad && this.sentinel && this.sentinel.isConnected) {
      this.scheduleCheck(next.sessionId, next.page, this.postLoadCheckDelayMs);
    }
  }

  public cancelPendingTrigger(): void {
    if (this.debounceTimer !== null) {
      this.clearTimer(this.debounceTimer);
      this.debounceTimer = null;
    }
    this.pendingTriggerKey = null;
  }

  public dispose(): void {
    this.disposed = true;
    this.disconnectObserver();
    this.cancelPendingTrigger();
    this.sentinel = null;
    this.isIntersecting = false;
    this.inFlightTriggerKey = null;
  }

  private canObserveCurrentState(): boolean {
    const s = this.state;
    return (
      !this.disposed &&
      s.enabled &&
      s.hasMore &&
      !s.isLoadingInitial &&
      s.sessionId > 0 &&
      this.sentinel !== null
    );
  }

  private disconnectObserver(): void {
    if (this.observer) {
      try {
        this.observer.disconnect();
      } catch {
        // ignore disconnect errors
      }
      this.observer = null;
    }
    this.observedSentinel = null;
    this.observerSessionId = 0;
  }

  private ensureObserverBound(): void {
    if (!this.createObserver || !this.sentinel) return;
    const targetSessionId = this.state.sessionId;

    if (
      this.observer &&
      this.observerSessionId === targetSessionId &&
      this.observedSentinel === this.sentinel
    ) {
      return;
    }

    this.disconnectObserver();

    const observer = this.createObserver(
      (entries) => {
        if (this.disposed || this.observer !== observer) return;
        if (this.state.sessionId !== targetSessionId) {
          this.disconnectObserver();
          return;
        }
        const lastEntry = entries[entries.length - 1];
        const intersecting = Boolean(
          lastEntry?.isIntersecting || entries.some((entry) => entry.isIntersecting),
        );
        this.isIntersecting = intersecting;
        if (intersecting) {
          this.scheduleCheck(targetSessionId, this.state.page, this.debounceMs);
        } else {
          this.cancelPendingTrigger();
        }
      },
      {
        root: null,
        rootMargin: `${this.rootMarginPx}px 0px`,
        threshold: 0,
      },
    );

    this.observer = observer;
    this.observedSentinel = this.sentinel;
    this.observerSessionId = targetSessionId;
    observer.observe(this.sentinel);
  }

  private isSentinelNearViewport(sentinel: SentinelElementLike): boolean {
    if (this.isIntersecting) return true;
    const rect = sentinel.getBoundingClientRect();
    const isVisibleLayout = rect.width > 0 || rect.height > 0;
    if (!isVisibleLayout) return false;
    return rect.bottom >= 0 && rect.top <= this.getViewportHeight() + this.rootMarginPx;
  }

  private scheduleCheck(expectedSessionId: number, expectedPage: number, baseDelayMs: number): void {
    const s = this.state;
    if (
      this.disposed ||
      !s.enabled ||
      s.sessionId !== expectedSessionId ||
      s.page !== expectedPage ||
      s.isLoadingInitial ||
      s.isLoadingMore ||
      !s.hasMore ||
      s.consecutiveEmptyLoads >= this.maxConsecutiveEmptyLoads
    ) {
      return;
    }

    const triggerKey = `${expectedSessionId}:${expectedPage}`;
    if (this.inFlightTriggerKey === triggerKey) return;

    this.cancelPendingTrigger();
    this.pendingTriggerKey = triggerKey;

    const currentNow = this.now();
    const settleRemaining = Math.max(0, this.settleUntil - currentNow);
    const cooldownRemaining = Math.max(
      0,
      this.lastAutoTriggerAt + this.minAutoTriggerIntervalMs - currentNow,
    );
    const delayMs = Math.max(baseDelayMs, settleRemaining, cooldownRemaining);

    this.debounceTimer = this.setTimer(() => {
      this.debounceTimer = null;
      this.pendingTriggerKey = null;

      const live = this.state;
      const sentinel = this.sentinel;
      if (
        this.disposed ||
        !sentinel ||
        !sentinel.isConnected ||
        !live.enabled ||
        live.sessionId !== expectedSessionId ||
        live.page !== expectedPage ||
        live.isLoadingInitial ||
        live.isLoadingMore ||
        !live.hasMore ||
        live.consecutiveEmptyLoads >= this.maxConsecutiveEmptyLoads
      ) {
        return;
      }

      if (this.inFlightTriggerKey === triggerKey) return;
      if (!this.isSentinelNearViewport(sentinel)) return;

      this.inFlightTriggerKey = triggerKey;
      this.lastAutoTriggerAt = this.now();

      try {
        const result = this.onTriggerLoad({ expectedSessionId, expectedPage });
        if (result && typeof (result as Promise<void>).finally === 'function') {
          (result as Promise<void>).finally(() => {
            if (this.inFlightTriggerKey === triggerKey) {
              this.inFlightTriggerKey = null;
            }
          });
        } else if (this.inFlightTriggerKey === triggerKey) {
          this.inFlightTriggerKey = null;
        }
      } catch {
        if (this.inFlightTriggerKey === triggerKey) {
          this.inFlightTriggerKey = null;
        }
      }
    }, delayMs);
  }
}
