import * as ort from 'onnxruntime-web';
import type { DetectedFaceInfo } from '../types/nexora';

export interface OnnxRunResult {
  canvas: HTMLCanvasElement;
  computeTarget: string;
}

async function createSession(
  modelBuffer: ArrayBuffer,
  preferHardwareAcceleration: boolean,
): Promise<{ session: ort.InferenceSession; computeTarget: string }> {
  ort.env.wasm.numThreads =
    typeof crossOriginIsolated !== 'undefined' && crossOriginIsolated ? 4 : 1;
  const bytes = new Uint8Array(modelBuffer);
  if (preferHardwareAcceleration && typeof navigator !== 'undefined' && 'gpu' in navigator) {
    try {
      const session = await ort.InferenceSession.create(bytes, {
        executionProviders: ['webgpu', 'wasm'],
      });
      return { session, computeTarget: 'WebGPU / WASM ONNX' };
    } catch {
      // Fallback gracefully to CPU WASM
    }
  }
  const session = await ort.InferenceSession.create(bytes, {
    executionProviders: ['wasm'],
  });
  return { session, computeTarget: 'CPU (WASM ONNX)' };
}

function imageDataToNchwFloat32(
  img: ImageData,
  normalizeMinusOneToOne: boolean,
): Float32Array {
  const { width: w, height: h, data } = img;
  const plane = w * h;
  const out = new Float32Array(3 * plane);
  for (let i = 0; i < plane; i++) {
    const o = i * 4;
    const r = data[o] / 255;
    const g = data[o + 1] / 255;
    const b = data[o + 2] / 255;
    if (normalizeMinusOneToOne) {
      out[i] = r * 2 - 1;
      out[plane + i] = g * 2 - 1;
      out[2 * plane + i] = b * 2 - 1;
    } else {
      out[i] = r;
      out[plane + i] = g;
      out[2 * plane + i] = b;
    }
  }
  return out;
}

function nchwFloat32ToImageData(
  data: Float32Array,
  w: number,
  h: number,
  denormalizeFromMinusOne: boolean,
): ImageData {
  const plane = w * h;
  const rgba = new Uint8ClampedArray(plane * 4);
  for (let i = 0; i < plane; i++) {
    const rRaw = data[i];
    const gRaw = data[plane + i];
    const bRaw = data[2 * plane + i];
    const rNorm = denormalizeFromMinusOne ? (rRaw + 1) * 0.5 : rRaw;
    const gNorm = denormalizeFromMinusOne ? (gRaw + 1) * 0.5 : gRaw;
    const bNorm = denormalizeFromMinusOne ? (bRaw + 1) * 0.5 : bRaw;
    const o = i * 4;
    rgba[o] = Math.max(0, Math.min(255, Math.round(rNorm * 255)));
    rgba[o + 1] = Math.max(0, Math.min(255, Math.round(gNorm * 255)));
    rgba[o + 2] = Math.max(0, Math.min(255, Math.round(bNorm * 255)));
    rgba[o + 3] = 255;
  }
  return new ImageData(rgba, w, h);
}

export async function validateOnnxBuffer(buffer: ArrayBuffer): Promise<void> {
  if (buffer.byteLength < 1024) {
    throw new Error('Selected file is too small to be a valid ONNX weight file.');
  }
  const session = await ort.InferenceSession.create(new Uint8Array(buffer), {
    executionProviders: ['wasm'],
  });
  if (session.inputNames.length === 0 || session.outputNames.length === 0) {
    await session.release();
    throw new Error('ONNX graph is missing input or output tensors.');
  }
  await session.release();
}

export async function restoreFacesWithGfpgan(
  source: HTMLCanvasElement,
  faces: DetectedFaceInfo[],
  modelBuffer: ArrayBuffer,
  preferHardwareAcceleration: boolean,
  onProgress: (stage: string) => void,
): Promise<OnnxRunResult> {
  const { session, computeTarget } = await createSession(
    modelBuffer,
    preferHardwareAcceleration,
  );
  try {
    const inputName = session.inputNames[0];
    const outputName = session.outputNames[0];
    const modelW = 512;
    const modelH = 512;

    const outCanvas = document.createElement('canvas');
    outCanvas.width = source.width;
    outCanvas.height = source.height;
    const outCtx = outCanvas.getContext('2d', { willReadFrequently: true });
    if (!outCtx) throw new Error('Canvas context error');
    outCtx.drawImage(source, 0, 0);

    const outImg = outCtx.getImageData(0, 0, source.width, source.height);
    const cropCanvas = document.createElement('canvas');
    cropCanvas.width = modelW;
    cropCanvas.height = modelH;
    const cropCtx = cropCanvas.getContext('2d', { willReadFrequently: true });
    if (!cropCtx) throw new Error('Crop context error');

    for (let i = 0; i < faces.length; i++) {
      onProgress(`Running GFPGAN on face ${i + 1}/${faces.length}...`);
      const face = faces[i];
      const cx = (face.bounds.left + face.bounds.right) * 0.5;
      const cy = (face.bounds.top + face.bounds.bottom) * 0.5;
      const side =
        Math.max(
          face.bounds.right - face.bounds.left,
          face.bounds.bottom - face.bounds.top,
        ) * 1.55;
      const half = side * 0.5;
      const left = Math.max(0, Math.round(cx - half));
      const top = Math.max(0, Math.round(cy - half));
      const right = Math.min(source.width, Math.round(cx + half));
      const bottom = Math.min(source.height, Math.round(cy + half));
      const cropW = Math.max(16, right - left);
      const cropH = Math.max(16, bottom - top);

      cropCtx.clearRect(0, 0, modelW, modelH);
      cropCtx.drawImage(source, left, top, cropW, cropH, 0, 0, modelW, modelH);
      const inputImg = cropCtx.getImageData(0, 0, modelW, modelH);
      const floatInput = imageDataToNchwFloat32(inputImg, true);

      const tensor = new ort.Tensor('float32', floatInput, [1, 3, modelH, modelW]);
      const results = await session.run({ [inputName]: tensor });
      const outTensor = results[outputName];
      const outData = outTensor.data as Float32Array;
      const restored512 = nchwFloat32ToImageData(outData, modelW, modelH, true);

      // Draw restored 512x512 back down to cropW x cropH
      cropCtx.putImageData(restored512, 0, 0);
      const resizedCanvas = document.createElement('canvas');
      resizedCanvas.width = cropW;
      resizedCanvas.height = cropH;
      const rCtx = resizedCanvas.getContext('2d', { willReadFrequently: true });
      if (!rCtx) continue;
      rCtx.drawImage(cropCanvas, 0, 0, cropW, cropH);
      const restoredCrop = rCtx.getImageData(0, 0, cropW, cropH);

      // Feathered elliptical blend to protect identity boundaries & background
      const cRx = cropW * 0.48;
      const cRy = cropH * 0.48;
      for (let y = 0; y < cropH; y++) {
        const destY = top + y;
        for (let x = 0; x < cropW; x++) {
          const destX = left + x;
          const nx = (x - cropW * 0.5) / cRx;
          const ny = (y - cropH * 0.5) / cRy;
          const dist = Math.sqrt(nx * nx + ny * ny);
          const alpha = Math.max(0, Math.min(1, 1 - Math.max(0, Math.min(1, (dist - 0.55) / 0.45))));
          if (alpha > 0.01) {
            const dIdx = (destY * source.width + destX) * 4;
            const sIdx = (y * cropW + x) * 4;
            const inv = 1 - alpha;
            outImg.data[dIdx] = Math.round(outImg.data[dIdx] * inv + restoredCrop.data[sIdx] * alpha);
            outImg.data[dIdx + 1] = Math.round(outImg.data[dIdx + 1] * inv + restoredCrop.data[sIdx + 1] * alpha);
            outImg.data[dIdx + 2] = Math.round(outImg.data[dIdx + 2] * inv + restoredCrop.data[sIdx + 2] * alpha);
          }
        }
      }
    }

    outCtx.putImageData(outImg, 0, 0);
    return { canvas: outCanvas, computeTarget };
  } finally {
    await session.release();
  }
}

export async function upscaleWithRealEsrgan(
  source: HTMLCanvasElement,
  scale: 2 | 4,
  modelBuffer: ArrayBuffer,
  preferHardwareAcceleration: boolean,
  lowRamTiledMode: boolean,
  onProgress: (stage: string) => void,
): Promise<OnnxRunResult> {
  const { session, computeTarget } = await createSession(
    modelBuffer,
    preferHardwareAcceleration,
  );
  try {
    const inputName = session.inputNames[0];
    const outputName = session.outputNames[0];

    const srcW = source.width;
    const srcH = source.height;
    const tileSize = lowRamTiledMode ? 128 : 192;
    const overlap = 8;

    const outW = srcW * scale;
    const outH = srcH * scale;
    const outCanvas = document.createElement('canvas');
    outCanvas.width = outW;
    outCanvas.height = outH;
    const outCtx = outCanvas.getContext('2d', { willReadFrequently: true });
    if (!outCtx) throw new Error('Unable to create output canvas');
    const outImg = outCtx.createImageData(outW, outH);

    const tileCanvas = document.createElement('canvas');
    const tileCtx = tileCanvas.getContext('2d', { willReadFrequently: true });
    if (!tileCtx) throw new Error('Unable to create tile canvas');

    const cols = Math.ceil(srcW / tileSize);
    const rows = Math.ceil(srcH / tileSize);
    const totalTiles = cols * rows;
    let count = 0;

    for (let row = 0; row < rows; row++) {
      for (let col = 0; col < cols; col++) {
        count++;
        onProgress(`Real-ESRGAN ${scale}× tile ${count}/${totalTiles}...`);

        const x0 = col * tileSize;
        const y0 = row * tileSize;
        const x1 = Math.min(srcW, x0 + tileSize);
        const y1 = Math.min(srcH, y0 + tileSize);

        const padX0 = Math.max(0, x0 - overlap);
        const padY0 = Math.max(0, y0 - overlap);
        const padX1 = Math.min(srcW, x1 + overlap);
        const padY1 = Math.min(srcH, y1 + overlap);

        const padW = padX1 - padX0;
        const padH = padY1 - padY0;
        tileCanvas.width = padW;
        tileCanvas.height = padH;
        tileCtx.drawImage(source, padX0, padY0, padW, padH, 0, 0, padW, padH);

        const padImg = tileCtx.getImageData(0, 0, padW, padH);
        const floatInput = imageDataToNchwFloat32(padImg, false);
        const tensor = new ort.Tensor('float32', floatInput, [1, 3, padH, padW]);

        const results = await session.run({ [inputName]: tensor });
        const outTensor = results[outputName];
        const oH = Number(outTensor.dims[2]);
        const oW = Number(outTensor.dims[3]);
        const upTile = nchwFloat32ToImageData(
          outTensor.data as Float32Array,
          oW,
          oH,
          false,
        );

        const cropOffX = (x0 - padX0) * scale;
        const cropOffY = (y0 - padY0) * scale;
        const validW = (x1 - x0) * scale;
        const validH = (y1 - y0) * scale;

        for (let vy = 0; vy < validH; vy++) {
          const destY = y0 * scale + vy;
          const srcY = cropOffY + vy;
          if (destY >= outH || srcY >= oH) continue;
          for (let vx = 0; vx < validW; vx++) {
            const destX = x0 * scale + vx;
            const srcX = cropOffX + vx;
            if (destX >= outW || srcX >= oW) continue;
            const dIdx = (destY * outW + destX) * 4;
            const sIdx = (srcY * oW + srcX) * 4;
            outImg.data[dIdx] = upTile.data[sIdx];
            outImg.data[dIdx + 1] = upTile.data[sIdx + 1];
            outImg.data[dIdx + 2] = upTile.data[sIdx + 2];
            outImg.data[dIdx + 3] = 255;
          }
        }
      }
    }

    outCtx.putImageData(outImg, 0, 0);
    return { canvas: outCanvas, computeTarget };
  } finally {
    await session.release();
  }
}
