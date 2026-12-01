import type { DetectedFaceInfo } from '../types/nexora';

interface NativeFaceDetectionResult {
  boundingBox: DOMRectReadOnly;
  landmarks?: Array<{
    type?: string;
    locations?: Array<{ x: number; y: number }>;
  }>;
}

interface NativeFaceDetector {
  detect(image: ImageBitmapSource): Promise<NativeFaceDetectionResult[]>;
}

declare global {
  interface Window {
    FaceDetector?: new (options?: {
      fastMode?: boolean;
      maxDetectedFaces?: number;
    }) => NativeFaceDetector;
  }
}

/**
 * Detects faces using Chrome/Edge native FaceDetector when supported,
 * and falls back to an offline YCbCr skin-chrominance connected-component analyzer
 * so every browser gets genuine image-driven face region detection.
 */
export async function detectFacesInCanvas(
  canvas: HTMLCanvasElement,
): Promise<DetectedFaceInfo[]> {
  if (typeof window !== 'undefined' && typeof window.FaceDetector === 'function') {
    try {
      const detector = new window.FaceDetector({
        fastMode: false,
        maxDetectedFaces: 8,
      });
      const rawFaces = await detector.detect(canvas);
      if (rawFaces.length > 0) {
        return rawFaces.map((face, idx) => {
          const box = face.boundingBox;
          const eyeLandmarks =
            face.landmarks?.filter((l) => l.type === 'eye') ?? [];
          const p0 = eyeLandmarks[0]?.locations?.[0] ?? null;
          const p1 = eyeLandmarks[1]?.locations?.[0] ?? null;
          return {
            id: idx,
            bounds: {
              left: Math.max(0, box.left),
              top: Math.max(0, box.top),
              right: Math.min(canvas.width, box.right),
              bottom: Math.min(canvas.height, box.bottom),
            },
            leftEye: p0 ? { x: p0.x, y: p0.y } : null,
            rightEye: p1 ? { x: p1.x, y: p1.y } : null,
            detectorSource: 'Web FaceDetector API',
          };
        });
      }
    } catch {
      // Fall back gracefully to YCbCr chrominance region analyzer
    }
  }

  return detectFacesByYCbCrRegions(canvas);
}

function detectFacesByYCbCrRegions(
  canvas: HTMLCanvasElement,
): DetectedFaceInfo[] {
  const ctx = canvas.getContext('2d', { willReadFrequently: true });
  if (!ctx) return [];

  const gridSize = 64;
  const off = document.createElement('canvas');
  off.width = gridSize;
  off.height = gridSize;
  const offCtx = off.getContext('2d', { willReadFrequently: true });
  if (!offCtx) return [];

  offCtx.drawImage(canvas, 0, 0, gridSize, gridSize);
  const { data } = offCtx.getImageData(0, 0, gridSize, gridSize);

  const skinMask = new Uint8Array(gridSize * gridSize);
  for (let i = 0; i < gridSize * gridSize; i++) {
    const r = data[i * 4];
    const g = data[i * 4 + 1];
    const b = data[i * 4 + 2];

    const y = 0.299 * r + 0.587 * g + 0.114 * b;
    const cb = 128 - 0.168736 * r - 0.331264 * g + 0.5 * b;
    const cr = 128 + 0.5 * r - 0.418688 * g - 0.081312 * b;

    if (
      y > 45 &&
      cb >= 77 &&
      cb <= 129 &&
      cr >= 133 &&
      cr <= 176 &&
      r > g * 0.92
    ) {
      skinMask[i] = 1;
    }
  }

  const visited = new Uint8Array(gridSize * gridSize);
  const regions: Array<{
    minX: number;
    maxX: number;
    minY: number;
    maxY: number;
    area: number;
  }> = [];

  const queue = new Int32Array(gridSize * gridSize);
  for (let start = 0; start < gridSize * gridSize; start++) {
    if (skinMask[start] === 0 || visited[start] === 1) continue;

    let head = 0;
    let tail = 0;
    queue[tail++] = start;
    visited[start] = 1;

    let minX = gridSize;
    let maxX = 0;
    let minY = gridSize;
    let maxY = 0;
    let area = 0;

    while (head < tail) {
      const idx = queue[head++];
      const gx = idx % gridSize;
      const gy = (idx / gridSize) | 0;
      area++;
      if (gx < minX) minX = gx;
      if (gx > maxX) maxX = gx;
      if (gy < minY) minY = gy;
      if (gy > maxY) maxY = gy;

      const neighbors = [
        gx > 0 ? idx - 1 : -1,
        gx < gridSize - 1 ? idx + 1 : -1,
        gy > 0 ? idx - gridSize : -1,
        gy < gridSize - 1 ? idx + gridSize : -1,
      ];
      for (const n of neighbors) {
        if (n >= 0 && skinMask[n] === 1 && visited[n] === 0) {
          visited[n] = 1;
          queue[tail++] = n;
        }
      }
    }

    const boxW = maxX - minX + 1;
    const boxH = maxY - minY + 1;
    const aspect = boxW / Math.max(1, boxH);
    const fill = area / Math.max(1, boxW * boxH);

    // Candidate head/face region heuristics
    if (area >= 24 && boxW >= 5 && boxH >= 6 && aspect >= 0.45 && aspect <= 1.65 && fill >= 0.32) {
      regions.push({ minX, maxX, minY, maxY, area });
    }
  }

  regions.sort((a, b) => b.area - a.area);
  const scaleX = canvas.width / gridSize;
  const scaleY = canvas.height / gridSize;

  return regions.slice(0, 4).map((reg, idx) => {
    const left = Math.max(0, reg.minX * scaleX);
    const top = Math.max(0, reg.minY * scaleY);
    const right = Math.min(canvas.width, (reg.maxX + 1) * scaleX);
    const bottom = Math.min(canvas.height, (reg.maxY + 1) * scaleY);
    const w = right - left;
    const h = bottom - top;

    return {
      id: idx,
      bounds: { left, top, right, bottom },
      leftEye: { x: left + w * 0.34, y: top + h * 0.38 },
      rightEye: { x: left + w * 0.66, y: top + h * 0.38 },
      detectorSource: 'YCbCr Chrominance Analyzer',
    };
  });
}
