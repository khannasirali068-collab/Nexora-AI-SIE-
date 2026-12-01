import type { DetectedFaceInfo, EnhancementParams } from '../types/nexora';

const nextFrame = () => new Promise<void>((resolve) => setTimeout(resolve, 0));

function canvasFromImageData(imageData: ImageData): HTMLCanvasElement {
  const canvas = document.createElement('canvas');
  canvas.width = imageData.width;
  canvas.height = imageData.height;
  const ctx = canvas.getContext('2d');
  if (!ctx) throw new Error('Unable to acquire 2D canvas context');
  ctx.putImageData(imageData, 0, 0);
  return canvas;
}

function getSourceImageData(source: HTMLCanvasElement): ImageData {
  const ctx = source.getContext('2d', { willReadFrequently: true });
  if (!ctx) throw new Error('Unable to read source canvas');
  return ctx.getImageData(0, 0, source.width, source.height);
}

function clampByte(v: number): number {
  return v < 0 ? 0 : v > 255 ? 255 : Math.round(v);
}

function smoothStep(edge0: number, edge1: number, x: number): number {
  const denom = Math.max(1, edge1 - edge0);
  const t = Math.max(0, Math.min(1, (x - edge0) / denom));
  return t * t * (3 - 2 * t);
}

function softClampHalo(value: number, original: number): number {
  const delta = Math.max(-46, Math.min(46, value - original));
  return clampByte(original + delta);
}

function ellipticalMask(
  x: number,
  y: number,
  cx: number,
  cy: number,
  rx: number,
  ry: number,
): number {
  const nx = (x - cx) / rx;
  const ny = (y - cy) / ry;
  const d = Math.sqrt(nx * nx + ny * ny);
  return Math.max(0, Math.min(1, 1 - smoothStep(0.45, 1.0, d)));
}

function radialMask(
  x: number,
  y: number,
  cx: number,
  cy: number,
  radius: number,
): number {
  const dx = x - cx;
  const dy = y - cy;
  const d = Math.sqrt(dx * dx + dy * dy) / Math.max(1, radius);
  return Math.max(0, Math.min(1, 1 - smoothStep(0.3, 1.0, d)));
}

function boxBlurRgba(
  src: Uint8ClampedArray,
  w: number,
  h: number,
  radius: number,
): Uint8ClampedArray {
  const temp = new Uint8ClampedArray(src.length);
  const dst = new Uint8ClampedArray(src.length);
  const kernel = radius * 2 + 1;

  for (let y = 0; y < h; y++) {
    const row = y * w;
    for (let x = 0; x < w; x++) {
      let r = 0;
      let g = 0;
      let b = 0;
      for (let dx = -radius; dx <= radius; dx++) {
        const sx = Math.max(0, Math.min(w - 1, x + dx));
        const off = (row + sx) * 4;
        r += src[off];
        g += src[off + 1];
        b += src[off + 2];
      }
      const outOff = (row + x) * 4;
      temp[outOff] = (r / kernel) | 0;
      temp[outOff + 1] = (g / kernel) | 0;
      temp[outOff + 2] = (b / kernel) | 0;
      temp[outOff + 3] = src[outOff + 3];
    }
  }

  for (let x = 0; x < w; x++) {
    for (let y = 0; y < h; y++) {
      let r = 0;
      let g = 0;
      let b = 0;
      for (let dy = -radius; dy <= radius; dy++) {
        const sy = Math.max(0, Math.min(h - 1, y + dy));
        const off = (sy * w + x) * 4;
        r += temp[off];
        g += temp[off + 1];
        b += temp[off + 2];
      }
      const outOff = (y * w + x) * 4;
      dst[outOff] = (r / kernel) | 0;
      dst[outOff + 1] = (g / kernel) | 0;
      dst[outOff + 2] = (b / kernel) | 0;
      dst[outOff + 3] = temp[outOff + 3];
    }
  }

  return dst;
}

export async function enhanceBlurAndDetail(
  source: HTMLCanvasElement,
  params: EnhancementParams,
  onProgress: (stage: string) => void,
): Promise<HTMLCanvasElement> {
  const img = getSourceImageData(source);
  const { width: w, height: h, data: src } = img;

  onProgress('Deconvolving moderate blur...');
  await nextFrame();

  const blurFine = boxBlurRgba(src, w, h, 1);
  const blurMedium = boxBlurRgba(src, w, h, 2);

  const deblurAmt = Math.max(0, Math.min(1, params.deblurStrength)) * 1.15;
  const sharpAmt = Math.max(0, Math.min(1, params.sharpenAmount)) * 1.35;
  const edgeThresh = Math.round(Math.max(0, Math.min(1, params.textureThreshold)) * 28);

  onProgress('Applying edge-aware controlled sharpening...');
  await nextFrame();

  const out = new Uint8ClampedArray(src.length);
  const pixelCount = w * h;
  for (let i = 0; i < pixelCount; i++) {
    const o = i * 4;
    const r = src[o];
    const g = src[o + 1];
    const b = src[o + 2];
    const a = src[o + 3];

    const rf = blurFine[o];
    const gf = blurFine[o + 1];
    const bf = blurFine[o + 2];

    const rm = blurMedium[o];
    const gm = blurMedium[o + 1];
    const bm = blurMedium[o + 2];

    const lumDiffFine = Math.abs((r - rf) * 3 + (g - gf) * 6 + (b - bf)) / 10;
    const lumDiffMed = Math.abs((r - rm) * 3 + (g - gm) * 6 + (b - bm)) / 10;

    const fineMask = smoothStep(edgeThresh * 0.6, edgeThresh * 1.8 + 6, lumDiffFine);
    const medMask = smoothStep(edgeThresh * 0.4, edgeThresh * 1.5 + 5, lumDiffMed);

    out[o] = softClampHalo(r + (r - rm) * deblurAmt * medMask + (r - rf) * sharpAmt * fineMask, r);
    out[o + 1] = softClampHalo(g + (g - gm) * deblurAmt * medMask + (g - gf) * sharpAmt * fineMask, g);
    out[o + 2] = softClampHalo(b + (b - bm) * deblurAmt * medMask + (b - bf) * sharpAmt * fineMask, b);
    out[o + 3] = a;
  }

  return canvasFromImageData(new ImageData(out, w, h));
}

function repairScratchesOutlierMedian(
  src: Uint8ClampedArray,
  w: number,
  h: number,
  strength: number,
): Uint8ClampedArray<ArrayBuffer> {
  const out = new Uint8ClampedArray(src.length);
  out.set(src);
  const outlierThreshold = Math.round(48 - Math.max(0, Math.min(1, strength)) * 28);
  const nr = new Int32Array(8);
  const ng = new Int32Array(8);
  const nb = new Int32Array(8);

  for (let y = 1; y < h - 1; y++) {
    for (let x = 1; x < w - 1; x++) {
      const idx = (y * w + x) * 4;
      const cr = src[idx];
      const cg = src[idx + 1];
      const cb = src[idx + 2];
      const cLum = (cr * 3 + cg * 6 + cb) / 10;

      let n = 0;
      let sumLum = 0;
      for (let dy = -1; dy <= 1; dy++) {
        for (let dx = -1; dx <= 1; dx++) {
          if (dx === 0 && dy === 0) continue;
          const p = ((y + dy) * w + (x + dx)) * 4;
          const pr = src[p];
          const pg = src[p + 1];
          const pb = src[p + 2];
          nr[n] = pr;
          ng[n] = pg;
          nb[n] = pb;
          sumLum += (pr * 3 + pg * 6 + pb) / 10;
          n++;
        }
      }

      const meanLum = sumLum / 8;
      if (Math.abs(cLum - meanLum) > outlierThreshold) {
        nr.sort();
        ng.sort();
        nb.sort();
        const mr = (nr[3] + nr[4]) * 0.5;
        const mg = (ng[3] + ng[4]) * 0.5;
        const mb = (nb[3] + nb[4]) * 0.5;
        out[idx] = clampByte(cr + (mr - cr) * strength);
        out[idx + 1] = clampByte(cg + (mg - cg) * strength);
        out[idx + 2] = clampByte(cb + (mb - cb) * strength);
      }
    }
  }
  return out;
}

function fastEdgePreservingDenoise(
  src: Uint8ClampedArray,
  w: number,
  h: number,
  strength: number,
): Uint8ClampedArray<ArrayBuffer> {
  const out = new Uint8ClampedArray(src.length);
  const sigmaColor = 18 + Math.max(0, Math.min(1, strength)) * 34;
  const invTwoSigmaSq = 1 / (2 * sigmaColor * sigmaColor);
  const blend = Math.max(0, Math.min(1, strength)) * 0.85;

  for (let y = 0; y < h; y++) {
    for (let x = 0; x < w; x++) {
      const idx = (y * w + x) * 4;
      const cr = src[idx];
      const cg = src[idx + 1];
      const cb = src[idx + 2];

      let sumR = 0;
      let sumG = 0;
      let sumB = 0;
      let sumW = 0;

      for (let dy = -1; dy <= 1; dy++) {
        const sy = Math.max(0, Math.min(h - 1, y + dy));
        for (let dx = -1; dx <= 1; dx++) {
          const sx = Math.max(0, Math.min(w - 1, x + dx));
          const p = (sy * w + sx) * 4;
          const pr = src[p];
          const pg = src[p + 1];
          const pb = src[p + 2];
          const distSq =
            ((pr - cr) * (pr - cr) + (pg - cg) * (pg - cg) + (pb - cb) * (pb - cb)) / 3;
          const weight = Math.exp(-distSq * invTwoSigmaSq);
          sumR += pr * weight;
          sumG += pg * weight;
          sumB += pb * weight;
          sumW += weight;
        }
      }

      out[idx] = clampByte(cr + (sumR / sumW - cr) * blend);
      out[idx + 1] = clampByte(cg + (sumG / sumW - cg) * blend);
      out[idx + 2] = clampByte(cb + (sumB / sumW - cb) * blend);
      out[idx + 3] = src[idx + 3];
    }
  }
  return out;
}

function findPercentileBounds(
  hist: Int32Array,
  lowTarget: number,
  highTarget: number,
): [number, number] {
  let acc = 0;
  let minIdx = 0;
  let maxIdx = 255;
  for (let i = 0; i <= 255; i++) {
    acc += hist[i];
    if (acc >= lowTarget) {
      minIdx = i;
      break;
    }
  }
  acc = 0;
  for (let i = 0; i <= 255; i++) {
    acc += hist[i];
    if (acc >= highTarget) {
      maxIdx = i;
      break;
    }
  }
  if (maxIdx <= minIdx + 8) return [0, 255];
  return [minIdx, maxIdx];
}

function applySoftSCurve(v: number, amount: number): number {
  const s = v * v * (3 - 2 * v);
  return Math.max(0, Math.min(1, v + (s - v) * amount));
}

export async function restoreOldPhoto(
  source: HTMLCanvasElement,
  params: EnhancementParams,
  onProgress: (stage: string) => void,
): Promise<HTMLCanvasElement> {
  const img = getSourceImageData(source);
  const { width: w, height: h } = img;
  let buf: Uint8ClampedArray<ArrayBuffer> = new Uint8ClampedArray(img.data.length);
  buf.set(img.data);

  if (params.scratchRepair > 0.05) {
    onProgress('Repairing fine scratches & dust artifacts...');
    await nextFrame();
    buf = repairScratchesOutlierMedian(buf, w, h, params.scratchRepair);
  }

  if (params.denoiseLevel > 0.05) {
    onProgress('Reducing archival grain noise...');
    await nextFrame();
    buf = fastEdgePreservingDenoise(buf, w, h, params.denoiseLevel);
  }

  onProgress('Recovering faded contrast & tonal balance...');
  await nextFrame();

  const total = w * h;
  const histR = new Int32Array(256);
  const histG = new Int32Array(256);
  const histB = new Int32Array(256);
  let sumR = 0;
  let sumG = 0;
  let sumB = 0;

  for (let i = 0; i < total; i++) {
    const o = i * 4;
    const r = buf[o];
    const g = buf[o + 1];
    const b = buf[o + 2];
    histR[r]++;
    histG[g]++;
    histB[b]++;
    sumR += r;
    sumG += g;
    sumB += b;
  }

  const lowCount = Math.round(total * 0.01);
  const highCount = Math.round(total * 0.99);
  const [rMin, rMax] = findPercentileBounds(histR, lowCount, highCount);
  const [gMin, gMax] = findPercentileBounds(histG, lowCount, highCount);
  const [bMin, bMax] = findPercentileBounds(histB, lowCount, highCount);

  const avgR = sumR / total;
  const avgG = sumG / total;
  const avgB = sumB / total;
  const avgGray = (avgR + avgG + avgB) / 3;
  const wbGainR = Math.max(0.82, Math.min(1.22, avgGray / Math.max(1, avgR)));
  const wbGainG = Math.max(0.85, Math.min(1.18, avgGray / Math.max(1, avgG)));
  const wbGainB = Math.max(0.82, Math.min(1.28, avgGray / Math.max(1, avgB)));

  const fadeBlend = Math.max(0, Math.min(1, params.fadeRecovery));
  const colorBlend = Math.max(0, Math.min(1, params.colorRestore));

  const rSpan = Math.max(16, rMax - rMin);
  const gSpan = Math.max(16, gMax - gMin);
  const bSpan = Math.max(16, bMax - bMin);

  const out = new Uint8ClampedArray(buf.length);
  for (let i = 0; i < total; i++) {
    const o = i * 4;
    const r = buf[o];
    const g = buf[o + 1];
    const b = buf[o + 2];

    const sr = Math.max(0, Math.min(255, ((r - rMin) / rSpan) * 255));
    const sg = Math.max(0, Math.min(255, ((g - gMin) / gSpan) * 255));
    const sb = Math.max(0, Math.min(255, ((b - bMin) / bSpan) * 255));

    const wbR = Math.max(0, Math.min(255, sr * (1 + (wbGainR - 1) * colorBlend)));
    const wbG = Math.max(0, Math.min(255, sg * (1 + (wbGainG - 1) * colorBlend)));
    const wbB = Math.max(0, Math.min(255, sb * (1 + (wbGainB - 1) * colorBlend)));

    const cr = applySoftSCurve(wbR / 255, 0.25 * fadeBlend) * 255;
    const cg = applySoftSCurve(wbG / 255, 0.25 * fadeBlend) * 255;
    const cb = applySoftSCurve(wbB / 255, 0.25 * fadeBlend) * 255;

    out[o] = clampByte(r + (cr - r) * fadeBlend);
    out[o + 1] = clampByte(g + (cg - g) * fadeBlend);
    out[o + 2] = clampByte(b + (cb - b) * fadeBlend);
    out[o + 3] = buf[o + 3];
  }

  return canvasFromImageData(new ImageData(out, w, h));
}

export async function enhancePortrait(
  source: HTMLCanvasElement,
  faces: DetectedFaceInfo[],
  params: EnhancementParams,
  onProgress: (stage: string) => void,
): Promise<HTMLCanvasElement> {
  const img = getSourceImageData(source);
  const { width: w, height: h, data: src } = img;

  onProgress('Separating illumination & natural skin texture...');
  await nextFrame();
  const lowFreq = boxBlurRgba(src, w, h, 4);

  const lightingLift = Math.max(0, Math.min(1, params.portraitLighting));
  const texturePreserve = Math.max(0, Math.min(1, params.skinTexturePreserve));
  const eyeBoost = Math.max(0, Math.min(1, params.eyeClarity));

  const useCenterFallback = faces.length === 0;
  const centerX = w * 0.5;
  const centerY = h * 0.42;
  const fallbackRx = w * 0.34;
  const fallbackRy = h * 0.38;

  onProgress('Balancing facial lighting without plastic smoothing...');
  await nextFrame();

  const out = new Uint8ClampedArray(src.length);
  for (let y = 0; y < h; y++) {
    for (let x = 0; x < w; x++) {
      const o = (y * w + x) * 4;
      const r = src[o];
      const g = src[o + 1];
      const b = src[o + 2];

      const lr = lowFreq[o];
      const lg = lowFreq[o + 1];
      const lb = lowFreq[o + 2];

      let faceWeight = 0;
      if (useCenterFallback) {
        faceWeight = ellipticalMask(x, y, centerX, centerY, fallbackRx, fallbackRy) * 0.7;
      } else {
        for (const face of faces) {
          const cx = (face.bounds.left + face.bounds.right) * 0.5;
          const cy = (face.bounds.top + face.bounds.bottom) * 0.5;
          const rx = Math.max(12, (face.bounds.right - face.bounds.left) * 0.62);
          const ry = Math.max(12, (face.bounds.bottom - face.bounds.top) * 0.68);
          const fw = ellipticalMask(x, y, cx, cy, rx, ry);
          if (fw > faceWeight) faceWeight = fw;
        }
      }

      let eyeWeight = 0;
      for (const face of faces) {
        const eyeRadius = Math.max(10, (face.bounds.right - face.bounds.left) * 0.14);
        if (face.leftEye) {
          eyeWeight = Math.max(eyeWeight, radialMask(x, y, face.leftEye.x, face.leftEye.y, eyeRadius));
        }
        if (face.rightEye) {
          eyeWeight = Math.max(eyeWeight, radialMask(x, y, face.rightEye.x, face.rightEye.y, eyeRadius));
        }
      }

      const lowLum = (lr * 0.299 + lg * 0.587 + lb * 0.114) / 255;
      const shadowMask = Math.pow(1 - lowLum, 1.4);
      const keyBoost = 1 + faceWeight * lightingLift * (0.14 + 0.28 * shadowMask);

      const hfScale = 0.72 + 0.36 * texturePreserve + eyeWeight * eyeBoost * 0.65;
      const hfR = (r - lr) * hfScale;
      const hfG = (g - lg) * hfScale;
      const hfB = (b - lb) * hfScale;

      const warmthR = 1 + faceWeight * lightingLift * 0.025;
      const warmthB = 1 - faceWeight * lightingLift * 0.015;

      out[o] = clampByte(lr * keyBoost * warmthR + hfR);
      out[o + 1] = clampByte(lg * keyBoost + hfG);
      out[o + 2] = clampByte(lb * keyBoost * warmthB + hfB);
      out[o + 3] = src[o + 3];
    }
  }

  return canvasFromImageData(new ImageData(out, w, h));
}

export async function computationalFaceClarity(
  source: HTMLCanvasElement,
  faces: DetectedFaceInfo[],
  strength: number,
  onProgress: (stage: string) => void,
): Promise<HTMLCanvasElement> {
  const img = getSourceImageData(source);
  const { width: w, height: h, data: src } = img;

  onProgress('Applying region-masked local micro-contrast (Non-AI)...');
  await nextFrame();

  const blurred = boxBlurRgba(src, w, h, 2);
  const gain = Math.max(0, Math.min(1, strength)) * 0.95;
  const out = new Uint8ClampedArray(src.length);

  for (let y = 0; y < h; y++) {
    for (let x = 0; x < w; x++) {
      const o = (y * w + x) * 4;
      let weight = faces.length === 0 ? 0.45 : 0;
      for (const face of faces) {
        const cx = (face.bounds.left + face.bounds.right) * 0.5;
        const cy = (face.bounds.top + face.bounds.bottom) * 0.5;
        const rx = Math.max(12, (face.bounds.right - face.bounds.left) * 0.58);
        const ry = Math.max(12, (face.bounds.bottom - face.bounds.top) * 0.64);
        const fw = ellipticalMask(x, y, cx, cy, rx, ry);
        if (fw > weight) weight = fw;
      }

      out[o] = softClampHalo(src[o] + (src[o] - blurred[o]) * gain * weight, src[o]);
      out[o + 1] = softClampHalo(src[o + 1] + (src[o + 1] - blurred[o + 1]) * gain * weight, src[o + 1]);
      out[o + 2] = softClampHalo(src[o + 2] + (src[o + 2] - blurred[o + 2]) * gain * weight, src[o + 2]);
      out[o + 3] = src[o + 3];
    }
  }

  return canvasFromImageData(new ImageData(out, w, h));
}

function lanczosKernel(x: number, a: number): number {
  if (x === 0) return 1;
  if (Math.abs(x) >= a) return 0;
  const px = Math.PI * x;
  return (Math.sin(px) / px) * (Math.sin(px / a) / (px / a));
}

export async function conventionalLanczosUpscale(
  source: HTMLCanvasElement,
  scale: 2 | 4,
  lowRamMode: boolean,
  onProgress: (stage: string) => void,
): Promise<HTMLCanvasElement> {
  const img = getSourceImageData(source);
  const { width: srcW, height: srcH, data: src } = img;
  const maxDim = lowRamMode ? 2800 : 4096;
  const targetW = Math.min(maxDim, srcW * scale);
  const targetH = Math.min(maxDim, srcH * scale);

  onProgress(`Resampling horizontally (${scale}× Lanczos-3)...`);
  await nextFrame();

  const a = 3;
  const horiz = new Uint8ClampedArray(targetW * srcH * 4);
  const xRatio = srcW / targetW;

  for (let xOut = 0; xOut < targetW; xOut++) {
    const center = (xOut + 0.5) * xRatio - 0.5;
    const left = Math.max(0, Math.floor(center - a + 1));
    const right = Math.min(srcW - 1, Math.ceil(center + a - 1));
    const weights = new Float32Array(right - left + 1);
    let wSum = 0;
    for (let kx = left; kx <= right; kx++) {
      const wVal = lanczosKernel(center - kx, a);
      weights[kx - left] = wVal;
      wSum += wVal;
    }
    const invSum = wSum !== 0 ? 1 / wSum : 1;

    for (let y = 0; y < srcH; y++) {
      let r = 0;
      let g = 0;
      let b = 0;
      let alpha = 0;
      for (let kx = left; kx <= right; kx++) {
        const wt = weights[kx - left] * invSum;
        const off = (y * srcW + kx) * 4;
        r += src[off] * wt;
        g += src[off + 1] * wt;
        b += src[off + 2] * wt;
        alpha += src[off + 3] * wt;
      }
      const outOff = (y * targetW + xOut) * 4;
      horiz[outOff] = clampByte(r);
      horiz[outOff + 1] = clampByte(g);
      horiz[outOff + 2] = clampByte(b);
      horiz[outOff + 3] = clampByte(alpha);
    }
  }

  onProgress(`Resampling vertically (${scale}× Lanczos-3)...`);
  await nextFrame();

  const out = new Uint8ClampedArray(targetW * targetH * 4);
  const yRatio = srcH / targetH;

  for (let yOut = 0; yOut < targetH; yOut++) {
    const center = (yOut + 0.5) * yRatio - 0.5;
    const top = Math.max(0, Math.floor(center - a + 1));
    const bottom = Math.min(srcH - 1, Math.ceil(center + a - 1));
    const weights = new Float32Array(bottom - top + 1);
    let wSum = 0;
    for (let ky = top; ky <= bottom; ky++) {
      const wVal = lanczosKernel(center - ky, a);
      weights[ky - top] = wVal;
      wSum += wVal;
    }
    const invSum = wSum !== 0 ? 1 / wSum : 1;

    for (let x = 0; x < targetW; x++) {
      let r = 0;
      let g = 0;
      let b = 0;
      let alpha = 0;
      for (let ky = top; ky <= bottom; ky++) {
        const wt = weights[ky - top] * invSum;
        const off = (ky * targetW + x) * 4;
        r += horiz[off] * wt;
        g += horiz[off + 1] * wt;
        b += horiz[off + 2] * wt;
        alpha += horiz[off + 3] * wt;
      }
      const outOff = (yOut * targetW + x) * 4;
      out[outOff] = clampByte(r);
      out[outOff + 1] = clampByte(g);
      out[outOff + 2] = clampByte(b);
      out[outOff + 3] = clampByte(alpha);
    }
  }

  return canvasFromImageData(new ImageData(out, targetW, targetH));
}
