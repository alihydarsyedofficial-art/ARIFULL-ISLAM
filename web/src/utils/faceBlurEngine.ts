import type { FaceBlurMode } from '../types';
import {
  GENDER_MODEL_INPUT_SIZE,
  TfliteGenderModel,
  buildGenderInputFromCanvas,
  loadBundledGenderModel,
} from './tfliteGenderRunner';

export type FaceGender = 'WOMAN' | 'MAN' | 'UNKNOWN';

export interface DetectedFaceBox {
  id: number;
  /** Normalized coordinates [0..1] in source video frame space */
  left: number;
  top: number;
  right: number;
  bottom: number;
  gender: FaceGender;
  confidence: number;
}

export function isWomenBlurEnabled(mode: FaceBlurMode): boolean {
  return mode === 'WOMEN_FACES' || mode === 'ALL_FACES' || mode === 'FULL_BLUR';
}

export function isMenBlurEnabled(mode: FaceBlurMode): boolean {
  return mode === 'MEN_FACES' || mode === 'ALL_FACES' || mode === 'FULL_BLUR';
}

export function needsAutoFaceDetection(mode: FaceBlurMode): boolean {
  return mode === 'WOMEN_FACES' || mode === 'MEN_FACES' || mode === 'ALL_FACES';
}

export function faceBlurFromGenderToggles(blurWomen: boolean, blurMen: boolean): FaceBlurMode {
  if (blurWomen && blurMen) return 'ALL_FACES';
  if (blurWomen) return 'WOMEN_FACES';
  if (blurMen) return 'MEN_FACES';
  return 'OFF';
}

export function getFaceBlurLabel(mode: FaceBlurMode): string {
  switch (mode) {
    case 'WOMEN_FACES':
      return 'Women Blur';
    case 'MEN_FACES':
      return 'Men Blur';
    case 'ALL_FACES':
      return 'All Faces Blur';
    case 'FULL_BLUR':
      return 'Full Blur';
    default:
      return 'Blur Off';
  }
}

interface FaceLandmarkPoint {
  x: number;
  y: number;
}

interface RawFaceRect {
  x: number;
  y: number;
  w: number;
  h: number;
  leftEye?: FaceLandmarkPoint;
  rightEye?: FaceLandmarkPoint;
  mouth?: FaceLandmarkPoint;
}

interface NativeFaceDetectorLike {
  detect: (
    image: CanvasImageSource,
  ) => Promise<
    Array<{
      boundingBox: DOMRectReadOnly;
      landmarks?: Array<{ type?: string; locations?: Array<{ x: number; y: number }> }>;
    }>
  >;
}

interface MediaPipeFaceDetectorLike {
  detect?: (image: CanvasImageSource) => {
    detections?: Array<{
      boundingBox?: { originX: number; originY: number; width: number; height: number };
      keypoints?: Array<{ x: number; y: number; name?: string }>;
    }>;
  };
}

interface TrackedFaceInternal {
  id: number;
  left: number;
  top: number;
  right: number;
  bottom: number;
  womanScoreEma: number;
  womanVotes: number;
  manVotes: number;
  neuralFrames: number;
  lastNeuralLogit: number | null;
  missFrames: number;
}

const SCAN_W = 384;
const SCAN_H = 216;

export class FaceBlurTracker {
  private scanCanvas: HTMLCanvasElement;
  private scanCtx: CanvasRenderingContext2D | null;
  private cropCanvas: HTMLCanvasElement;
  private cropCtx: CanvasRenderingContext2D | null;
  private genderInputBuffer: Float32Array;
  private genderModel: TfliteGenderModel | null = null;
  private genderInitStarted = false;
  private mosaicCanvas: HTMLCanvasElement;
  private mosaicCtx: CanvasRenderingContext2D | null;
  private nativeDetector: NativeFaceDetectorLike | null = null;
  private nativeFailed = false;
  private mpDetector: MediaPipeFaceDetectorLike | null = null;
  private mpInitStarted = false;
  private tracks: TrackedFaceInternal[] = [];
  private nextId = 1;
  private busy = false;
  public taintedFrameError = false;
  public activeModelLabel = 'Structural Fallback';

  constructor() {
    this.scanCanvas = document.createElement('canvas');
    this.scanCanvas.width = SCAN_W;
    this.scanCanvas.height = SCAN_H;
    this.scanCtx = this.scanCanvas.getContext('2d', { willReadFrequently: true });

    this.cropCanvas = document.createElement('canvas');
    this.cropCanvas.width = GENDER_MODEL_INPUT_SIZE;
    this.cropCanvas.height = GENDER_MODEL_INPUT_SIZE;
    this.cropCtx = this.cropCanvas.getContext('2d', { willReadFrequently: true });
    this.genderInputBuffer = new Float32Array(
      GENDER_MODEL_INPUT_SIZE * GENDER_MODEL_INPUT_SIZE * 3,
    );

    this.mosaicCanvas = document.createElement('canvas');
    this.mosaicCanvas.width = 48;
    this.mosaicCanvas.height = 48;
    this.mosaicCtx = this.mosaicCanvas.getContext('2d');

    if (typeof window !== 'undefined') {
      const win = window as unknown as {
        FaceDetector?: new (opts?: Record<string, unknown>) => NativeFaceDetectorLike;
        __TRICKA4IF_MP_FACE_DETECTOR__?: MediaPipeFaceDetectorLike;
      };
      if (win.__TRICKA4IF_MP_FACE_DETECTOR__?.detect) {
        this.mpDetector = win.__TRICKA4IF_MP_FACE_DETECTOR__;
        this.refreshModelLabel();
      } else {
        this.initBundledBlazeFace();
      }
      this.initBundledGenderModel();
      if (typeof win.FaceDetector === 'function') {
        try {
          this.nativeDetector = new win.FaceDetector({ fastMode: true, maxDetectedFaces: 8 });
        } catch {
          this.nativeDetector = null;
        }
      }
    }
  }

  private refreshModelLabel(): void {
    if (this.mpDetector && this.genderModel) {
      this.activeModelLabel = 'BlazeFace + UTKFace Gender TFLite';
    } else if (this.genderModel) {
      this.activeModelLabel = 'UTKFace Gender TFLite';
    } else if (this.mpDetector) {
      this.activeModelLabel = 'BlazeFace Short Range (tflite)';
    } else {
      this.activeModelLabel = 'Structural Fallback';
    }
  }

  private initBundledGenderModel(): void {
    if (this.genderInitStarted || typeof window === 'undefined') return;
    this.genderInitStarted = true;
    void (async () => {
      const model = await loadBundledGenderModel('/models/model_gender_q.tflite');
      if (model) {
        this.genderModel = model;
        this.refreshModelLabel();
      }
    })();
  }

  private initBundledBlazeFace(): void {
    if (this.mpInitStarted || typeof window === 'undefined' || typeof WebAssembly !== 'object') return;
    this.mpInitStarted = true;
    void (async () => {
      try {
        const vision = await import('@mediapipe/tasks-vision');
        const fileset = await vision.FilesetResolver.forVisionTasks('/mediapipe/wasm');
        const detector = await vision.FaceDetector.createFromOptions(fileset, {
          baseOptions: {
            modelAssetPath: '/models/blaze_face_short_range.tflite',
          },
          runningMode: 'IMAGE',
          minDetectionConfidence: 0.45,
          minSuppressionThreshold: 0.3,
        });
        this.mpDetector = detector as unknown as MediaPipeFaceDetectorLike;
        this.refreshModelLabel();
      } catch {
        // Fallback smoothly to native FaceDetector or offline structural scanner
      }
    })();
  }

  public reset(): void {
    this.tracks = [];
    this.taintedFrameError = false;
  }

  public async scanVideoFrame(video: HTMLVideoElement): Promise<DetectedFaceBox[]> {
    if (
      this.busy ||
      !this.scanCtx ||
      video.readyState < 2 ||
      video.videoWidth < 16 ||
      video.videoHeight < 16
    ) {
      return this.toOutputBoxes();
    }
    this.busy = true;
    try {
      try {
        this.scanCtx.clearRect(0, 0, SCAN_W, SCAN_H);
        this.scanCtx.drawImage(video, 0, 0, SCAN_W, SCAN_H);
      } catch {
        this.taintedFrameError = true;
        return this.toOutputBoxes();
      }

      let imageData: ImageData;
      try {
        imageData = this.scanCtx.getImageData(0, 0, SCAN_W, SCAN_H);
        this.taintedFrameError = false;
      } catch {
        this.taintedFrameError = true;
        return this.toOutputBoxes();
      }

      let rawFaces: RawFaceRect[] = [];

      // Stage 1: MediaPipe BlazeFace Short Range (.tflite) if loaded
      if (this.mpDetector?.detect) {
        try {
          const mpRes = this.mpDetector.detect(this.scanCanvas);
          if (Array.isArray(mpRes?.detections)) {
            this.refreshModelLabel();
            rawFaces = mpRes.detections
              .map((det) => {
                const bb = det.boundingBox;
                if (!bb || bb.width < 12 || bb.height < 12) return null;
                const kps = det.keypoints || [];
                const leftEye = kps[0] ? { x: kps[0].x * SCAN_W, y: kps[0].y * SCAN_H } : undefined;
                const rightEye = kps[1] ? { x: kps[1].x * SCAN_W, y: kps[1].y * SCAN_H } : undefined;
                const mouth = kps[3] ? { x: kps[3].x * SCAN_W, y: kps[3].y * SCAN_H } : undefined;
                return {
                  x: bb.originX,
                  y: bb.originY,
                  w: bb.width,
                  h: bb.height,
                  leftEye,
                  rightEye,
                  mouth,
                } as RawFaceRect;
              })
              .filter((r): r is RawFaceRect => r !== null);
          }
        } catch {
          this.mpDetector = null;
        }
      }

      // Stage 2: Hardware-accelerated native browser FaceDetector API with landmark extraction
      if (rawFaces.length === 0 && this.nativeDetector && !this.nativeFailed) {
        try {
          const detected = await this.nativeDetector.detect(this.scanCanvas);
          rawFaces = detected
            .map((d) => {
              const lm = Array.isArray(d.landmarks) ? d.landmarks : [];
              const eyes = lm.filter((l) => l.type === 'eye' && l.locations?.[0]);
              const mouthLm = lm.find((l) => l.type === 'mouth' && l.locations?.[0]);
              return {
                x: d.boundingBox.x,
                y: d.boundingBox.y,
                w: d.boundingBox.width,
                h: d.boundingBox.height,
                leftEye: eyes[0]?.locations?.[0],
                rightEye: eyes[1]?.locations?.[0],
                mouth: mouthLm?.locations?.[0],
              };
            })
            .filter((r) => r.w >= 12 && r.h >= 12);
        } catch {
          this.nativeFailed = true;
        }
      }

      // Stage 3: Offline Integral-Image Structural Face + Bilateral Eye/Nose/Mouth Geometry Verifier
      if (rawFaces.length === 0) {
        rawFaces = detectStructuralFaces(imageData);
      }

      this.updateTracks(rawFaces, imageData);
      return this.toOutputBoxes();
    } finally {
      this.busy = false;
    }
  }

  private updateTracks(rawFaces: RawFaceRect[], img: ImageData): void {
    const usedTrackIds = new Set<number>();

    for (const raw of rawFaces) {
      const padX = raw.w * 0.1;
      const padY = raw.h * 0.12;
      const left = clamp01((raw.x - padX) / SCAN_W);
      const top = clamp01((raw.y - padY) / SCAN_H);
      const right = clamp01((raw.x + raw.w + padX) / SCAN_W);
      const bottom = clamp01((raw.y + raw.h + padY) / SCAN_H);
      if (right - left < 0.045 || bottom - top < 0.06) continue;
      if (right - left > 0.78 && bottom - top > 0.85) continue;

      let bestTrack: TrackedFaceInternal | null = null;
      let bestIou = 0.2;
      for (const t of this.tracks) {
        if (usedTrackIds.has(t.id)) continue;
        const iou = computeIou(t.left, t.top, t.right, t.bottom, left, top, right, bottom);
        if (iou > bestIou) {
          bestIou = iou;
          bestTrack = t;
        }
      }

      const heuristicWomanProb = estimateWomanScore(img, raw);
      let womanScore = heuristicWomanProb;
      let useNeuralHysteresis = false;
      let neuralLogitUsed: number | null = bestTrack?.lastNeuralLogit ?? null;
      let ranNeuralThisFrame = false;

      if (this.genderModel && this.cropCtx) {
        const shouldRunNeural =
          !bestTrack ||
          bestTrack.lastNeuralLogit === null ||
          bestTrack.neuralFrames < 3 ||
          bestTrack.neuralFrames % 4 === 0;
        if (shouldRunNeural) {
          try {
            const gPadX = raw.w * 0.14;
            const gPadY = raw.h * 0.18;
            const input = buildGenderInputFromCanvas(
              this.scanCanvas,
              this.cropCanvas,
              this.cropCtx,
              this.genderInputBuffer,
              raw.x - gPadX,
              raw.y - gPadY,
              raw.w + gPadX * 2,
              raw.h + gPadY * 2,
            );
            const pred = this.genderModel.predict(input);
            neuralLogitUsed = pred.womanLogit;
            ranNeuralThisFrame = true;
          } catch {
            neuralLogitUsed = bestTrack?.lastNeuralLogit ?? null;
          }
        }
        if (neuralLogitUsed !== null) {
          const clampedH = Math.min(0.99, Math.max(0.01, heuristicWomanProb));
          const heuristicLogit = Math.log(clampedH / (1 - clampedH));
          const fusedLogit = Math.max(
            -4.2,
            Math.min(4.2, neuralLogitUsed * 0.9 + heuristicLogit * 0.1),
          );
          womanScore = 1 / (1 + Math.exp(-fusedLogit));
          useNeuralHysteresis = true;
        }
      }
      const votedWoman = useNeuralHysteresis ? womanScore >= 0.56 : womanScore >= 0.6;
      const votedMan = useNeuralHysteresis ? womanScore <= 0.44 : womanScore <= 0.4;

      if (bestTrack) {
        usedTrackIds.add(bestTrack.id);
        bestTrack.left = bestTrack.left * 0.42 + left * 0.58;
        bestTrack.top = bestTrack.top * 0.42 + top * 0.58;
        bestTrack.right = bestTrack.right * 0.42 + right * 0.58;
        bestTrack.bottom = bestTrack.bottom * 0.42 + bottom * 0.58;
        bestTrack.womanScoreEma = bestTrack.womanScoreEma * 0.65 + womanScore * 0.35;
        if (votedWoman) bestTrack.womanVotes = Math.min(12, bestTrack.womanVotes + 1);
        if (votedMan) bestTrack.manVotes = Math.min(12, bestTrack.manVotes + 1);
        bestTrack.neuralFrames = bestTrack.neuralFrames + (ranNeuralThisFrame || neuralLogitUsed !== null ? 1 : 0);
        bestTrack.lastNeuralLogit = neuralLogitUsed;
        bestTrack.missFrames = 0;
      } else {
        const id = this.nextId++;
        usedTrackIds.add(id);
        this.tracks.push({
          id,
          left,
          top,
          right,
          bottom,
          womanScoreEma: womanScore,
          womanVotes: votedWoman ? 1 : 0,
          manVotes: votedMan ? 1 : 0,
          neuralFrames: ranNeuralThisFrame ? 1 : 0,
          lastNeuralLogit: neuralLogitUsed,
          missFrames: 0,
        });
      }
    }

    this.tracks = this.tracks
      .map((t) => (usedTrackIds.has(t.id) ? t : { ...t, missFrames: t.missFrames + 1 }))
      .filter((t) => t.missFrames <= 2);
  }

  private toOutputBoxes(): DetectedFaceBox[] {
    return this.tracks.map((t) => {
      let gender: FaceGender = 'UNKNOWN';
      if (t.womanScoreEma >= 0.51 && t.womanVotes >= t.manVotes) {
        gender = 'WOMAN';
      } else if (t.womanScoreEma <= 0.49 && t.manVotes >= t.womanVotes) {
        gender = 'MAN';
      } else {
        gender = t.womanScoreEma >= 0.5 ? 'WOMAN' : 'MAN';
      }
      const confidence = Math.min(1, Math.abs(t.womanScoreEma - 0.5) * 2.2);
      return {
        id: t.id,
        left: t.left,
        top: t.top,
        right: t.right,
        bottom: t.bottom,
        gender,
        confidence,
      };
    });
  }

  public isFrameTainted(): boolean {
    return this.taintedFrameError;
  }

  public renderOverlay(
    overlayCanvas: HTMLCanvasElement,
    video: HTMLVideoElement,
    faces: DetectedFaceBox[],
    mode: FaceBlurMode,
  ): number {
    const dpr = Math.min(window.devicePixelRatio || 1, 2);
    const cssW = Math.max(1, overlayCanvas.clientWidth);
    const cssH = Math.max(1, overlayCanvas.clientHeight);
    const targetW = Math.round(cssW * dpr);
    const targetH = Math.round(cssH * dpr);
    if (overlayCanvas.width !== targetW || overlayCanvas.height !== targetH) {
      overlayCanvas.width = targetW;
      overlayCanvas.height = targetH;
    }

    const ctx = overlayCanvas.getContext('2d');
    if (!ctx) return 0;
    ctx.setTransform(dpr, 0, 0, dpr, 0, 0);
    ctx.clearRect(0, 0, cssW, cssH);

    if (!needsAutoFaceDetection(mode)) return 0;
    if (this.taintedFrameError || faces.length === 0) {
      return 0;
    }

    const vw = video.videoWidth || 16;
    const vh = video.videoHeight || 9;
    const videoAspect = vw / vh;
    const boxAspect = cssW / cssH;
    let drawW = cssW;
    let drawH = cssH;
    let offsetX = 0;
    let offsetY = 0;
    if (videoAspect > boxAspect) {
      drawH = cssW / videoAspect;
      offsetY = (cssH - drawH) / 2;
    } else {
      drawW = cssH * videoAspect;
      offsetX = (cssW - drawW) / 2;
    }

    const wantWomenOnly = mode === 'WOMEN_FACES';
    const wantMenOnly = mode === 'MEN_FACES';
    const wantAllFaces = mode === 'ALL_FACES';
    let blurredCount = 0;

    for (const face of faces) {
      const shouldBlur =
        wantAllFaces ||
        (wantWomenOnly && face.gender === 'WOMAN') ||
        (wantMenOnly && face.gender === 'MAN');
      if (!shouldBlur) continue;
      blurredCount++;

      const x = offsetX + face.left * drawW;
      const y = offsetY + face.top * drawH;
      const w = Math.max(24, (face.right - face.left) * drawW);
      const h = Math.max(28, (face.bottom - face.top) * drawH);
      const cx = x + w / 2;
      const cy = y + h / 2;
      const rx = w * 0.52;
      const ry = h * 0.52;

      ctx.save();
      ctx.beginPath();
      ctx.ellipse(cx, cy, rx, ry, 0, 0, Math.PI * 2);
      ctx.clip();

      let drewMosaic = false;
      if (this.mosaicCtx && video.readyState >= 2 && !this.taintedFrameError) {
        try {
          const sx = Math.max(0, face.left * vw);
          const sy = Math.max(0, face.top * vh);
          const sw = Math.max(8, (face.right - face.left) * vw);
          const sh = Math.max(8, (face.bottom - face.top) * vh);
          const blockW = 8;
          const blockH = 8;
          this.mosaicCanvas.width = blockW;
          this.mosaicCanvas.height = blockH;
          this.mosaicCtx.imageSmoothingEnabled = true;
          this.mosaicCtx.drawImage(video, sx, sy, sw, sh, 0, 0, blockW, blockH);

          ctx.imageSmoothingEnabled = false;
          ctx.drawImage(
            this.mosaicCanvas,
            0,
            0,
            blockW,
            blockH,
            cx - rx * 1.05,
            cy - ry * 1.05,
            rx * 2.1,
            ry * 2.1,
          );
          ctx.imageSmoothingEnabled = true;
          drewMosaic = true;
        } catch {
          this.taintedFrameError = true;
          drewMosaic = false;
        }
      }

      const grad = ctx.createRadialGradient(
        cx,
        cy,
        Math.min(rx, ry) * 0.15,
        cx,
        cy,
        Math.max(rx, ry),
      );
      if (drewMosaic) {
        grad.addColorStop(0, 'rgba(14, 17, 28, 0.72)');
        grad.addColorStop(0.75, 'rgba(14, 17, 28, 0.58)');
        grad.addColorStop(1, 'rgba(14, 17, 28, 0.25)');
      } else {
        grad.addColorStop(0, 'rgba(12, 15, 24, 0.96)');
        grad.addColorStop(0.78, 'rgba(12, 15, 24, 0.88)');
        grad.addColorStop(1, 'rgba(12, 15, 24, 0.35)');
      }
      ctx.fillStyle = grad;
      ctx.fillRect(cx - rx, cy - ry, rx * 2, ry * 2);
      ctx.restore();

      ctx.save();
      ctx.beginPath();
      ctx.ellipse(cx, cy, rx, ry, 0, 0, Math.PI * 2);
      ctx.strokeStyle =
        face.gender === 'WOMAN'
          ? 'rgba(244, 114, 182, 0.65)'
          : face.gender === 'MAN'
            ? 'rgba(56, 189, 248, 0.65)'
            : 'rgba(167, 139, 250, 0.55)';
      ctx.lineWidth = 1.5;
      ctx.stroke();
      ctx.restore();
    }

    return blurredCount;
  }
}

/**
 * Offline Structural Face & Facial-Landmark Verifier:
 * Proposes compact head-proportioned candidates and validates EVERY candidate against
 * bilateral dark eye-socket depressions, central nose-bridge luminance ridge, and
 * lower-band mouth gradient — rejecting bare hands, arms, and flat skin-colored walls.
 */
function detectStructuralFaces(img: ImageData): RawFaceRect[] {
  const step = 2;
  const gw = Math.floor(img.width / step);
  const gh = Math.floor(img.height / step);
  const rawMask = new Uint8Array(gw * gh);
  const data = img.data;

  let sumR = 0;
  let sumB = 0;
  let sampleCount = 0;
  for (let i = 0; i < data.length; i += 64) {
    sumR += data[i];
    sumB += data[i + 2];
    sampleCount++;
  }
  const meanR = sumR / Math.max(1, sampleCount);
  const meanB = sumB / Math.max(1, sampleCount);
  const isCoolScene = meanB > meanR + 6;
  const minCr = isCoolScene ? 128 : 133;
  const maxCb = isCoolScene ? 134 : 128;
  const minRbRatio = isCoolScene ? 0.9 : 1.02;

  for (let gy = 0; gy < gh; gy++) {
    const sy = gy * step;
    for (let gx = 0; gx < gw; gx++) {
      const sx = gx * step;
      const idx = (sy * img.width + sx) * 4;
      const r = data[idx];
      const g = data[idx + 1];
      const b = data[idx + 2];

      const y = 0.299 * r + 0.587 * g + 0.114 * b;
      const cb = 128 - 0.168736 * r - 0.331264 * g + 0.5 * b;
      const cr = 128 + 0.5 * r - 0.418688 * g - 0.081312 * b;
      const isSkin =
        y > 38 &&
        y < 245 &&
        cb >= 77 &&
        cb <= maxCb &&
        cr >= minCr &&
        cr <= 175 &&
        r >= g * 0.9 &&
        r >= b * minRbRatio &&
        cr - cb >= (isCoolScene ? 4 : 12);
      if (isSkin) {
        rawMask[gy * gw + gx] = 1;
      }
    }
  }

  const mask = new Uint8Array(rawMask);
  for (let gy = 1; gy < gh - 1; gy++) {
    const row = gy * gw;
    for (let gx = 1; gx < gw - 1; gx++) {
      const idx = row + gx;
      if (!rawMask[idx]) {
        if ((rawMask[idx - gw] && rawMask[idx + gw]) || (rawMask[idx - 1] && rawMask[idx + 1])) {
          mask[idx] = 1;
        }
      }
    }
  }

  const visited = new Uint8Array(gw * gh);
  const queue = new Int32Array(gw * gh);
  const candidates: Array<RawFaceRect & { area: number; score: number }> = [];

  for (let i = 0; i < gw * gh; i++) {
    if (!mask[i] || visited[i]) continue;
    let head = 0;
    let tail = 0;
    queue[tail++] = i;
    visited[i] = 1;

    let minX = gw;
    let maxX = 0;
    let minY = gh;
    let maxY = 0;
    let count = 0;

    while (head < tail) {
      const curr = queue[head++];
      const cx = curr % gw;
      const cy = (curr - cx) / gw;
      count++;
      if (cx < minX) minX = cx;
      if (cx > maxX) maxX = cx;
      if (cy < minY) minY = cy;
      if (cy > maxY) maxY = cy;

      const neighbors = [
        cx > 0 ? curr - 1 : -1,
        cx < gw - 1 ? curr + 1 : -1,
        cy > 0 ? curr - gw : -1,
        cy < gh - 1 ? curr + gw : -1,
      ];
      for (const n of neighbors) {
        if (n >= 0 && mask[n] && !visited[n]) {
          visited[n] = 1;
          queue[tail++] = n;
        }
      }
    }

    const bw = maxX - minX + 1;
    const bh = maxY - minY + 1;
    const fillRatio = count / (bw * bh);
    const aspect = bw / Math.max(1, bh);

    if (
      bw >= 7 &&
      bh >= 9 &&
      bw <= gw * 0.52 &&
      bh <= gh * 0.72 &&
      fillRatio >= 0.42 &&
      aspect >= 0.58 &&
      aspect <= 1.32
    ) {
      const headH = aspect < 0.7 ? Math.round(bw * 1.24) : bh;
      const rect: RawFaceRect = {
        x: minX * step,
        y: minY * step,
        w: bw * step,
        h: Math.min(bh, headH) * step,
      };
      const verified = verifyFacialAnatomy(img, rect);
      if (verified.passed) {
        candidates.push({
          ...rect,
          leftEye: verified.leftEye,
          rightEye: verified.rightEye,
          mouth: verified.mouth,
          area: rect.w * rect.h,
          score: verified.score,
        });
      }
    }
  }

  candidates.sort((a, b) => b.score * Math.sqrt(b.area) - a.score * Math.sqrt(a.area));
  return candidates.slice(0, 8).map(({ x, y, w, h, leftEye, rightEye, mouth }) => ({
    x,
    y,
    w,
    h,
    leftEye,
    rightEye,
    mouth,
  }));
}

function verifyFacialAnatomy(
  img: ImageData,
  rect: RawFaceRect,
): {
  passed: boolean;
  score: number;
  leftEye?: FaceLandmarkPoint;
  rightEye?: FaceLandmarkPoint;
  mouth?: FaceLandmarkPoint;
} {
  const { x, y, w, h } = rect;
  const forehead = regionStats(img, x + w * 0.25, y + h * 0.1, x + w * 0.75, y + h * 0.26);
  const leftEyeBox = regionStats(img, x + w * 0.17, y + h * 0.28, x + w * 0.43, y + h * 0.46);
  const rightEyeBox = regionStats(img, x + w * 0.57, y + h * 0.28, x + w * 0.83, y + h * 0.46);
  const noseBridge = regionStats(img, x + w * 0.42, y + h * 0.34, x + w * 0.58, y + h * 0.62);
  const cheekL = regionStats(img, x + w * 0.15, y + h * 0.5, x + w * 0.38, y + h * 0.68);
  const cheekR = regionStats(img, x + w * 0.62, y + h * 0.5, x + w * 0.85, y + h * 0.68);
  const mouthBand = regionStats(img, x + w * 0.28, y + h * 0.68, x + w * 0.72, y + h * 0.86);

  const cheekAvg = (cheekL.luma + cheekR.luma) * 0.5;
  const skinBase = (forehead.luma + cheekAvg) * 0.5;

  // 1) Both eye sockets must be symmetrically darker than forehead/cheeks AND have eye-lid edge gradient
  const leftEyeContrast = skinBase - leftEyeBox.luma;
  const rightEyeContrast = skinBase - rightEyeBox.luma;
  const eyeSymmetry = Math.abs(leftEyeBox.luma - rightEyeBox.luma);
  const hasBilateralEyes =
    leftEyeContrast >= 4.0 &&
    rightEyeContrast >= 4.0 &&
    eyeSymmetry <= 28 &&
    (leftEyeBox.grad + rightEyeBox.grad) * 0.5 >= 4.5;

  // 2) Nose bridge between eyes is brighter than average eye sockets
  const eyeAvg = (leftEyeBox.luma + rightEyeBox.luma) * 0.5;
  const hasNoseRidge = noseBridge.luma - eyeAvg >= 2.5;

  // 3) Lower mouth region exhibits mouth-line gradient or lip redness contrast (rejects flat walls/palms)
  const hasMouthFeature = mouthBand.grad >= 3.8 || Math.abs(mouthBand.redness - (cheekL.redness + cheekR.redness) * 0.5) >= 3.2;

  const score =
    (hasBilateralEyes ? 2.0 : 0) +
    (hasNoseRidge ? 1.0 : 0) +
    (hasMouthFeature ? 1.0 : 0);

  return {
    passed: hasBilateralEyes && (hasNoseRidge || hasMouthFeature),
    score,
    leftEye: { x: x + w * 0.3, y: y + h * 0.37 },
    rightEye: { x: x + w * 0.7, y: y + h * 0.37 },
    mouth: { x: x + w * 0.5, y: y + h * 0.77 },
  };
}

function estimateWomanScore(img: ImageData, rect: RawFaceRect): number {
  const x = rect.x;
  const y = rect.y;
  const w = rect.w;
  const h = rect.h;

  const forehead = regionStats(img, x + w * 0.28, y + h * 0.12, x + w * 0.72, y + h * 0.26);
  const cheekL = regionStats(img, x + w * 0.16, y + h * 0.44, x + w * 0.36, y + h * 0.62);
  const cheekR = regionStats(img, x + w * 0.64, y + h * 0.44, x + w * 0.84, y + h * 0.62);
  const upperLip = regionStats(img, x + w * 0.34, y + h * 0.63, x + w * 0.66, y + h * 0.73);
  const mouth = regionStats(img, x + w * 0.34, y + h * 0.72, x + w * 0.66, y + h * 0.83);
  const chin = regionStats(img, x + w * 0.26, y + h * 0.82, x + w * 0.74, y + h * 0.97);
  const brows = regionStats(img, x + w * 0.2, y + h * 0.24, x + w * 0.8, y + h * 0.35);

  const skinLuma = (forehead.luma + cheekL.luma + cheekR.luma) / 3;
  const skinGrad = (cheekL.grad + cheekR.grad) / 2;
  const skinRed = (cheekL.redness + cheekR.redness) / 2;

  let womanLogit = 0.0;

  const chinDrop = skinLuma - chin.luma;
  const chinTextureRatio = chin.grad / Math.max(1, skinGrad);
  if (chinDrop > 14 && chinTextureRatio > 1.18) {
    womanLogit -= 1.35;
  } else if (chinDrop > 8 && chinTextureRatio > 1.05) {
    womanLogit -= 0.72;
  } else if (chinDrop < 4 && chinTextureRatio < 1.02) {
    womanLogit += 0.55;
  }

  const mustacheDrop = skinLuma - upperLip.luma;
  if (mustacheDrop > 11) {
    womanLogit -= 0.85;
  } else if (mustacheDrop < 3.5) {
    womanLogit += 0.35;
  }

  const lipRedBoost = mouth.redness - skinRed;
  if (lipRedBoost > 9) {
    womanLogit += 0.65;
  } else if (lipRedBoost > 4) {
    womanLogit += 0.25;
  }

  const sideLeft = regionStats(img, x - w * 0.26, y + h * 0.5, x - w * 0.03, y + h * 0.98);
  const sideRight = regionStats(img, x + w * 1.03, y + h * 0.5, x + w * 1.26, y + h * 0.98);
  const hairTop = regionStats(img, x + w * 0.2, y - h * 0.14, x + w * 0.8, y + h * 0.08);
  const sideSimilarity =
    (Math.abs(sideLeft.luma - hairTop.luma) + Math.abs(sideRight.luma - hairTop.luma)) * 0.5;
  if (sideSimilarity < 24 && Math.abs(sideLeft.luma - sideRight.luma) < 22) {
    womanLogit += 0.52;
  }

  const browDrop = forehead.luma - brows.luma;
  if (browDrop > 22) womanLogit -= 0.28;
  const aspect = w / Math.max(1, h);
  if (aspect > 0.96) womanLogit -= 0.22;
  else if (aspect < 0.82) womanLogit += 0.2;

  return 1 / (1 + Math.exp(-womanLogit));
}

function regionStats(
  img: ImageData,
  rx0: number,
  ry0: number,
  rx1: number,
  ry1: number,
): { luma: number; redness: number; grad: number } {
  const x0 = Math.max(0, Math.min(img.width - 1, Math.floor(rx0)));
  const y0 = Math.max(0, Math.min(img.height - 1, Math.floor(ry0)));
  const x1 = Math.max(x0 + 1, Math.min(img.width, Math.ceil(rx1)));
  const y1 = Math.max(y0 + 1, Math.min(img.height, Math.ceil(ry1)));

  const data = img.data;
  let lumaSum = 0;
  let redSum = 0;
  let gradSum = 0;
  let count = 0;

  for (let py = y0; py < y1; py++) {
    let prevLuma = -1;
    for (let px = x0; px < x1; px++) {
      const idx = (py * img.width + px) * 4;
      const r = data[idx];
      const g = data[idx + 1];
      const b = data[idx + 2];
      const luma = 0.299 * r + 0.587 * g + 0.114 * b;
      lumaSum += luma;
      redSum += r - 0.5 * (g + b);
      if (prevLuma >= 0) gradSum += Math.abs(luma - prevLuma);
      prevLuma = luma;
      count++;
    }
  }
  if (count === 0) return { luma: 128, redness: 0, grad: 0 };
  return {
    luma: lumaSum / count,
    redness: redSum / count,
    grad: gradSum / count,
  };
}

function computeIou(
  ax0: number,
  ay0: number,
  ax1: number,
  ay1: number,
  bx0: number,
  by0: number,
  bx1: number,
  by1: number,
): number {
  const ix0 = Math.max(ax0, bx0);
  const iy0 = Math.max(ay0, by0);
  const ix1 = Math.min(ax1, bx1);
  const iy1 = Math.min(ay1, by1);
  const iw = Math.max(0, ix1 - ix0);
  const ih = Math.max(0, iy1 - iy0);
  const inter = iw * ih;
  if (inter <= 0) return 0;
  const areaA = Math.max(1e-6, (ax1 - ax0) * (ay1 - ay0));
  const areaB = Math.max(1e-6, (bx1 - bx0) * (by1 - by0));
  return inter / (areaA + areaB - inter);
}

function clamp01(v: number): number {
  return v < 0 ? 0 : v > 1 ? 1 : v;
}
