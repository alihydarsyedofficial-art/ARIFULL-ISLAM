/**
 * Zero-dependency pure-TypeScript TFLite FlatBuffer runner for UTKFace `model_gender_q.tflite`.
 * Loads the exact same `.tflite` binary bundled for Android (`[1, 128, 128, 3]` RGB [0..1]
 * -> `[probMale, probFemale]`), without pulling 20MB+ TF.js/WASM bundles into Web or Electron EXE.
 *
 * Supported TFLite built-in ops:
 *  - DEQUANTIZE (F16 -> F32)
 *  - CONV_2D (Padding_SAME=0 / Padding_VALID=1)
 *  - MAX_POOL_2D (Padding_SAME=0 / Padding_VALID=1)
 *  - LEAKY_RELU
 *  - RESHAPE
 *  - FULLY_CONNECTED
 *  - SOFTMAX
 */

export const GENDER_MODEL_INPUT_SIZE = 128;

const OP_CONV_2D = 3;
const OP_DEQUANTIZE = 6;
const OP_FULLY_CONNECTED = 9;
const OP_MAX_POOL_2D = 17;
const OP_RESHAPE = 22;
const OP_SOFTMAX = 25;
const OP_LEAKY_RELU = 98;

const TENSOR_FLOAT32 = 0;
const TENSOR_FLOAT16 = 1;
const TENSOR_INT32 = 2;

const PADDING_SAME = 0;

interface ParsedTensor {
  index: number;
  type: number;
  shape: number[];
  bufferIndex: number;
  data: Float32Array | Int32Array | null;
}

interface ParsedOp {
  opcode: number;
  inputs: number[];
  outputs: number[];
  // CONV_2D / MAX_POOL_2D options
  padding: number;
  strideW: number;
  strideH: number;
  filterW: number;
  filterH: number;
  // LEAKY_RELU / SOFTMAX
  alpha: number;
  beta: number;
}

export interface GenderPrediction {
  probMale: number;
  probFemale: number;
  womanLogit: number;
}

function float16ToFloat32(h: number): number {
  const s = (h & 0x8000) >> 15;
  const e = (h & 0x7c00) >> 10;
  const f = h & 0x03ff;
  if (e === 0) {
    return (s ? -1 : 1) * Math.pow(2, -14) * (f / 1024);
  }
  if (e === 0x1f) {
    return f ? NaN : (s ? -1 : 1) * Infinity;
  }
  return (s ? -1 : 1) * Math.pow(2, e - 15) * (1 + f / 1024);
}

class FlatBufferReader {
  private view: DataView;
  private bytes: Uint8Array;

  constructor(buffer: ArrayBuffer | Uint8Array) {
    if (buffer instanceof Uint8Array) {
      this.bytes = buffer;
      this.view = new DataView(buffer.buffer, buffer.byteOffset, buffer.byteLength);
    } else {
      this.bytes = new Uint8Array(buffer);
      this.view = new DataView(buffer);
    }
  }

  get byteLength(): number {
    return this.bytes.byteLength;
  }

  u8(o: number): number {
    return this.bytes[o];
  }

  u16(o: number): number {
    return this.view.getUint16(o, true);
  }

  u32(o: number): number {
    return this.view.getUint32(o, true);
  }

  i32(o: number): number {
    return this.view.getInt32(o, true);
  }

  f32(o: number): number {
    return this.view.getFloat32(o, true);
  }

  vec(o: number): { base: number; count: number } {
    const p = o + this.u32(o);
    return { base: p + 4, count: this.u32(p) };
  }

  vtField(tbl: number, idx: number): number {
    const vt = tbl - this.i32(tbl);
    const vtSize = this.u16(vt);
    const offPos = 4 + idx * 2;
    if (offPos >= vtSize) return 0;
    const rel = this.u16(vt + offPos);
    return rel ? tbl + rel : 0;
  }

  tblAt(p: number): number {
    return p + this.u32(p);
  }

  sliceBytes(dataVecField: number): Uint8Array {
    const { base, count } = this.vec(dataVecField);
    return this.bytes.subarray(base, base + count);
  }
}

export class TfliteGenderModel {
  private tensors: ParsedTensor[];
  private ops: ParsedOp[];
  private inputTensorIndex: number;
  private outputTensorIndex: number;
  private scratch: Map<number, Float32Array> = new Map();

  private constructor(
    tensors: ParsedTensor[],
    ops: ParsedOp[],
    inputTensorIndex: number,
    outputTensorIndex: number,
  ) {
    this.tensors = tensors;
    this.ops = ops;
    this.inputTensorIndex = inputTensorIndex;
    this.outputTensorIndex = outputTensorIndex;
  }

  public static fromBuffer(buffer: ArrayBuffer | Uint8Array): TfliteGenderModel {
    const fb = new FlatBufferReader(buffer);
    if (fb.byteLength < 16) {
      throw new Error('Invalid TFLite buffer: too short');
    }
    const magic =
      String.fromCharCode(fb.u8(4)) +
      String.fromCharCode(fb.u8(5)) +
      String.fromCharCode(fb.u8(6)) +
      String.fromCharCode(fb.u8(7));
    if (magic !== 'TFL3') {
      throw new Error(`Unsupported TFLite magic: ${magic}`);
    }

    const root = fb.u32(0);

    // Operator codes
    const opcodesField = fb.vtField(root, 1);
    const opcodesVec = fb.vec(opcodesField);
    const opcodes: number[] = [];
    for (let i = 0; i < opcodesVec.count; i++) {
      const ot = fb.tblAt(opcodesVec.base + i * 4);
      const depField = fb.vtField(ot, 0);
      const dep = depField ? fb.u8(depField) : 0;
      const bcField = fb.vtField(ot, 3);
      const bc = bcField ? fb.i32(bcField) : dep;
      opcodes.push(bc || dep);
    }

    // Raw buffers
    const buffersField = fb.vtField(root, 4);
    const buffersVec = fb.vec(buffersField);
    const rawBuffers: (Uint8Array | null)[] = [];
    for (let i = 0; i < buffersVec.count; i++) {
      const bt = fb.tblAt(buffersVec.base + i * 4);
      const dataField = fb.vtField(bt, 0);
      rawBuffers.push(dataField ? fb.sliceBytes(dataField) : null);
    }

    // Subgraph 0
    const subsVec = fb.vec(fb.vtField(root, 2));
    const st = fb.tblAt(subsVec.base);

    const tensorsVec = fb.vec(fb.vtField(st, 0));
    const tensors: ParsedTensor[] = [];
    for (let i = 0; i < tensorsVec.count; i++) {
      const tt = fb.tblAt(tensorsVec.base + i * 4);
      const shapeField = fb.vtField(tt, 0);
      const shape: number[] = [];
      if (shapeField) {
        const sv = fb.vec(shapeField);
        for (let j = 0; j < sv.count; j++) {
          shape.push(fb.i32(sv.base + j * 4));
        }
      }
      const typeField = fb.vtField(tt, 1);
      const type = typeField ? fb.u8(typeField) : TENSOR_FLOAT32;
      const bufField = fb.vtField(tt, 2);
      const bufferIndex = bufField ? fb.u32(bufField) : 0;
      const raw = rawBuffers[bufferIndex];

      let data: Float32Array | Int32Array | null = null;
      if (raw && raw.byteLength > 0) {
        if (type === TENSOR_FLOAT16) {
          const count = raw.byteLength >>> 1;
          const out = new Float32Array(count);
          const dv = new DataView(raw.buffer, raw.byteOffset, raw.byteLength);
          for (let k = 0; k < count; k++) {
            out[k] = float16ToFloat32(dv.getUint16(k * 2, true));
          }
          data = out;
        } else if (type === TENSOR_FLOAT32) {
          const count = raw.byteLength >>> 2;
          const out = new Float32Array(count);
          const dv = new DataView(raw.buffer, raw.byteOffset, raw.byteLength);
          for (let k = 0; k < count; k++) {
            out[k] = dv.getFloat32(k * 4, true);
          }
          data = out;
        } else if (type === TENSOR_INT32) {
          const count = raw.byteLength >>> 2;
          const out = new Int32Array(count);
          const dv = new DataView(raw.buffer, raw.byteOffset, raw.byteLength);
          for (let k = 0; k < count; k++) {
            out[k] = dv.getInt32(k * 4, true);
          }
          data = out;
        }
      }

      tensors.push({ index: i, type, shape, bufferIndex, data });
    }

    const inputsVec = fb.vec(fb.vtField(st, 1));
    const outputsVec = fb.vec(fb.vtField(st, 2));
    const inputTensorIndex = fb.i32(inputsVec.base);
    const outputTensorIndex = fb.i32(outputsVec.base);

    const opsVec = fb.vec(fb.vtField(st, 3));
    const ops: ParsedOp[] = [];
    for (let i = 0; i < opsVec.count; i++) {
      const ot = fb.tblAt(opsVec.base + i * 4);
      const oiField = fb.vtField(ot, 0);
      const oi = oiField ? fb.u32(oiField) : 0;
      const opcode = opcodes[oi];

      const insVec = fb.vec(fb.vtField(ot, 1));
      const inputs: number[] = [];
      for (let j = 0; j < insVec.count; j++) inputs.push(fb.i32(insVec.base + j * 4));

      const outsVec = fb.vec(fb.vtField(ot, 2));
      const outputs: number[] = [];
      for (let j = 0; j < outsVec.count; j++) outputs.push(fb.i32(outsVec.base + j * 4));

      const op: ParsedOp = {
        opcode,
        inputs,
        outputs,
        padding: 1,
        strideW: 1,
        strideH: 1,
        filterW: 1,
        filterH: 1,
        alpha: 0.2,
        beta: 1.0,
      };

      const optField = fb.vtField(ot, 4);
      if (optField) {
        const bt = fb.tblAt(optField);
        if (opcode === OP_CONV_2D) {
          const pf = fb.vtField(bt, 0);
          const swf = fb.vtField(bt, 1);
          const shf = fb.vtField(bt, 2);
          op.padding = pf ? fb.u8(pf) : PADDING_SAME;
          op.strideW = swf ? fb.i32(swf) : 1;
          op.strideH = shf ? fb.i32(shf) : 1;
        } else if (opcode === OP_MAX_POOL_2D) {
          const pf = fb.vtField(bt, 0);
          const swf = fb.vtField(bt, 1);
          const shf = fb.vtField(bt, 2);
          const fwf = fb.vtField(bt, 3);
          const fhf = fb.vtField(bt, 4);
          op.padding = pf ? fb.u8(pf) : PADDING_SAME;
          op.strideW = swf ? fb.i32(swf) : 2;
          op.strideH = shf ? fb.i32(shf) : 2;
          op.filterW = fwf ? fb.i32(fwf) : 2;
          op.filterH = fhf ? fb.i32(fhf) : 2;
        } else if (opcode === OP_LEAKY_RELU) {
          const af = fb.vtField(bt, 0);
          op.alpha = af ? fb.f32(af) : 0.2;
        } else if (opcode === OP_SOFTMAX) {
          const bf = fb.vtField(bt, 0);
          op.beta = bf ? fb.f32(bf) : 1.0;
        }
      }

      if (
        opcode !== OP_DEQUANTIZE &&
        opcode !== OP_CONV_2D &&
        opcode !== OP_MAX_POOL_2D &&
        opcode !== OP_LEAKY_RELU &&
        opcode !== OP_RESHAPE &&
        opcode !== OP_FULLY_CONNECTED &&
        opcode !== OP_SOFTMAX
      ) {
        throw new Error(`Unsupported TFLite opcode: ${opcode}`);
      }

      ops.push(op);
    }

    const model = new TfliteGenderModel(tensors, ops, inputTensorIndex, outputTensorIndex);
    // Pre-dequantize constant weight/bias tensors once at load time
    for (const op of ops) {
      if (op.opcode === OP_DEQUANTIZE) {
        const src = tensors[op.inputs[0]];
        if (src?.data instanceof Float32Array) {
          model.scratch.set(op.outputs[0], src.data);
        }
      }
    }
    return model;
  }

  private getFloatBuf(index: number, minLen: number): Float32Array {
    let arr = this.scratch.get(index);
    if (!arr || arr.length !== minLen) {
      arr = new Float32Array(minLen);
      this.scratch.set(index, arr);
    }
    return arr;
  }

  private getReadBuf(index: number): Float32Array {
    const cached = this.scratch.get(index);
    if (cached) return cached;
    const t = this.tensors[index];
    if (t?.data instanceof Float32Array) return t.data;
    throw new Error(`Missing float tensor buffer for index ${index}`);
  }

  /**
   * Runs inference on a Float32Array of length `128 * 128 * 3` normalized to `[0..1]` RGB (NHWC).
   * Returns `[probMale, probFemale]` and clamped `womanLogit`.
   */
  public predict(rgbInput: Float32Array): GenderPrediction {
    const expectedLen = GENDER_MODEL_INPUT_SIZE * GENDER_MODEL_INPUT_SIZE * 3;
    if (rgbInput.length !== expectedLen) {
      throw new Error(`Expected input length ${expectedLen}, got ${rgbInput.length}`);
    }
    this.scratch.set(this.inputTensorIndex, rgbInput);

    for (const op of this.ops) {
      switch (op.opcode) {
        case OP_DEQUANTIZE:
          // Already pre-dequantized once at model init
          break;
        case OP_CONV_2D:
          this.runConv2D(op);
          break;
        case OP_MAX_POOL_2D:
          this.runMaxPool2D(op);
          break;
        case OP_LEAKY_RELU:
          this.runLeakyRelu(op);
          break;
        case OP_RESHAPE:
          this.scratch.set(op.outputs[0], this.getReadBuf(op.inputs[0]));
          break;
        case OP_FULLY_CONNECTED:
          this.runFullyConnected(op);
          break;
        case OP_SOFTMAX:
          this.runSoftmax(op);
          break;
        default:
          break;
      }
    }

    const out = this.getReadBuf(this.outputTensorIndex);
    const probMale = Number.isFinite(out[0]) ? Math.min(0.9999, Math.max(0.0001, out[0])) : 0.5;
    const probFemale = Number.isFinite(out[1]) ? Math.min(0.9999, Math.max(0.0001, out[1])) : 0.5;
    const rawLogit = Math.log(probFemale / probMale);
    const womanLogit = Math.max(-4.2, Math.min(4.2, rawLogit));
    return { probMale, probFemale, womanLogit };
  }

  private runConv2D(op: ParsedOp): void {
    const inTensor = this.tensors[op.inputs[0]];
    const wTensor = this.tensors[op.inputs[1]];
    const outTensor = this.tensors[op.outputs[0]];

    const [, inH, inW, inC] = inTensor.shape;
    const [outC, kH, kW] = wTensor.shape;
    const [, outH, outW] = outTensor.shape;

    const input = this.getReadBuf(op.inputs[0]);
    const weights = this.getReadBuf(op.inputs[1]);
    const bias = op.inputs.length > 2 && op.inputs[2] >= 0 ? this.getReadBuf(op.inputs[2]) : null;
    const output = this.getFloatBuf(op.outputs[0], outH * outW * outC);

    const padH =
      op.padding === PADDING_SAME
        ? Math.max(0, Math.floor(((outH - 1) * op.strideH + kH - inH) / 2))
        : 0;
    const padW =
      op.padding === PADDING_SAME
        ? Math.max(0, Math.floor(((outW - 1) * op.strideW + kW - inW) / 2))
        : 0;

    const strideH = op.strideH;
    const strideW = op.strideW;
    const kWC = kW * inC;
    const ocStride = kH * kWC;

    for (let oy = 0; oy < outH; oy++) {
      const inYOrigin = oy * strideH - padH;
      const outRowOff = oy * outW * outC;
      for (let ox = 0; ox < outW; ox++) {
        const inXOrigin = ox * strideW - padW;
        const outBase = outRowOff + ox * outC;

        for (let oc = 0; oc < outC; oc++) {
          let sum = bias ? bias[oc] : 0;
          const wOcBase = oc * ocStride;
          for (let ky = 0; ky < kH; ky++) {
            const iy = inYOrigin + ky;
            if (iy < 0 || iy >= inH) continue;
            const inRowBase = iy * inW * inC;
            const wKyBase = wOcBase + ky * kWC;
            for (let kx = 0; kx < kW; kx++) {
              const ix = inXOrigin + kx;
              if (ix < 0 || ix >= inW) continue;
              const inIdx = inRowBase + ix * inC;
              const wIdx = wKyBase + kx * inC;
              for (let ic = 0; ic < inC; ic++) {
                sum += input[inIdx + ic] * weights[wIdx + ic];
              }
            }
          }
          output[outBase + oc] = sum;
        }
      }
    }
  }

  private runMaxPool2D(op: ParsedOp): void {
    const inTensor = this.tensors[op.inputs[0]];
    const outTensor = this.tensors[op.outputs[0]];
    const [, inH, inW, c] = inTensor.shape;
    const [, outH, outW] = outTensor.shape;

    const input = this.getReadBuf(op.inputs[0]);
    const output = this.getFloatBuf(op.outputs[0], outH * outW * c);

    const padH =
      op.padding === PADDING_SAME
        ? Math.max(0, Math.floor(((outH - 1) * op.strideH + op.filterH - inH) / 2))
        : 0;
    const padW =
      op.padding === PADDING_SAME
        ? Math.max(0, Math.floor(((outW - 1) * op.strideW + op.filterW - inW) / 2))
        : 0;

    for (let oy = 0; oy < outH; oy++) {
      const inYOrigin = oy * op.strideH - padH;
      const outRowOff = oy * outW * c;
      for (let ox = 0; ox < outW; ox++) {
        const inXOrigin = ox * op.strideW - padW;
        const outBase = outRowOff + ox * c;
        for (let ch = 0; ch < c; ch++) {
          let maxVal = -Infinity;
          for (let ky = 0; ky < op.filterH; ky++) {
            const iy = inYOrigin + ky;
            if (iy < 0 || iy >= inH) continue;
            const inRowBase = iy * inW * c;
            for (let kx = 0; kx < op.filterW; kx++) {
              const ix = inXOrigin + kx;
              if (ix < 0 || ix >= inW) continue;
              const v = input[inRowBase + ix * c + ch];
              if (v > maxVal) maxVal = v;
            }
          }
          output[outBase + ch] = maxVal === -Infinity ? 0 : maxVal;
        }
      }
    }
  }

  private runLeakyRelu(op: ParsedOp): void {
    const input = this.getReadBuf(op.inputs[0]);
    const output = this.getFloatBuf(op.outputs[0], input.length);
    const alpha = op.alpha;
    for (let i = 0; i < input.length; i++) {
      const v = input[i];
      output[i] = v >= 0 ? v : v * alpha;
    }
  }

  private runFullyConnected(op: ParsedOp): void {
    const wTensor = this.tensors[op.inputs[1]];
    const [outDim, inDim] = wTensor.shape;
    const input = this.getReadBuf(op.inputs[0]);
    const weights = this.getReadBuf(op.inputs[1]);
    const bias = op.inputs.length > 2 && op.inputs[2] >= 0 ? this.getReadBuf(op.inputs[2]) : null;
    const output = this.getFloatBuf(op.outputs[0], outDim);

    for (let o = 0; o < outDim; o++) {
      let sum = bias ? bias[o] : 0;
      const wOff = o * inDim;
      for (let i = 0; i < inDim; i++) {
        sum += input[i] * weights[wOff + i];
      }
      output[o] = sum;
    }
  }

  private runSoftmax(op: ParsedOp): void {
    const input = this.getReadBuf(op.inputs[0]);
    const output = this.getFloatBuf(op.outputs[0], input.length);
    const beta = op.beta;
    let maxVal = -Infinity;
    for (let i = 0; i < input.length; i++) {
      if (input[i] > maxVal) maxVal = input[i];
    }
    let sumExp = 0;
    for (let i = 0; i < input.length; i++) {
      const e = Math.exp((input[i] - maxVal) * beta);
      output[i] = e;
      sumExp += e;
    }
    const inv = sumExp > 0 ? 1 / sumExp : 1 / input.length;
    for (let i = 0; i < input.length; i++) {
      output[i] *= inv;
    }
  }
}

let cachedModelPromise: Promise<TfliteGenderModel | null> | null = null;
let cachedModelInstance: TfliteGenderModel | null = null;

export function getLoadedGenderModel(): TfliteGenderModel | null {
  return cachedModelInstance;
}

export async function loadBundledGenderModel(
  modelUrl = '/models/model_gender_q.tflite',
): Promise<TfliteGenderModel | null> {
  if (cachedModelInstance) return cachedModelInstance;
  if (cachedModelPromise) return cachedModelPromise;
  if (typeof fetch !== 'function') return null;

  cachedModelPromise = (async () => {
    try {
      const res = await fetch(modelUrl);
      if (!res.ok) return null;
      const buf = await res.arrayBuffer();
      const model = TfliteGenderModel.fromBuffer(buf);
      cachedModelInstance = model;
      return model;
    } catch {
      cachedModelPromise = null;
      return null;
    }
  })();
  return cachedModelPromise;
}

/**
 * Helper to convert a cropped face ImageData/Canvas directly to normalized `[128*128*3]` RGB Float32Array.
 */
export function buildGenderInputFromCanvas(
  sourceCanvas: HTMLCanvasElement,
  cropCanvas: HTMLCanvasElement,
  cropCtx: CanvasRenderingContext2D,
  inputBuffer: Float32Array,
  sx: number,
  sy: number,
  sw: number,
  sh: number,
): Float32Array {
  const s = GENDER_MODEL_INPUT_SIZE;
  const srcX = Math.max(0, Math.min(sourceCanvas.width - 1, Math.floor(sx)));
  const srcY = Math.max(0, Math.min(sourceCanvas.height - 1, Math.floor(sy)));
  const srcW = Math.max(1, Math.min(sourceCanvas.width - srcX, Math.ceil(sw)));
  const srcH = Math.max(1, Math.min(sourceCanvas.height - srcY, Math.ceil(sh)));

  cropCtx.clearRect(0, 0, s, s);
  cropCtx.drawImage(sourceCanvas, srcX, srcY, srcW, srcH, 0, 0, s, s);
  const imgData = cropCtx.getImageData(0, 0, s, s).data;
  const totalPixels = s * s;
  for (let i = 0, j = 0; i < totalPixels; i++, j += 4) {
    const outIdx = i * 3;
    inputBuffer[outIdx] = imgData[j] / 255;
    inputBuffer[outIdx + 1] = imgData[j + 1] / 255;
    inputBuffer[outIdx + 2] = imgData[j + 2] / 255;
  }
  return inputBuffer;
}
