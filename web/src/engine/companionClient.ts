import type { CompanionHealthState, EnhancementMode } from '../types/nexora';

export async function checkCompanionHealth(
  baseUrl: string,
): Promise<CompanionHealthState> {
  const cleanUrl = baseUrl.trim().replace(/\/+$/, '');
  if (!cleanUrl.startsWith('http://') && !cleanUrl.startsWith('https://')) {
    return { status: 'error', message: 'URL must start with http:// or https://' };
  }
  try {
    const controller = new AbortController();
    const timer = setTimeout(() => controller.abort(), 5000);
    const resp = await fetch(`${cleanUrl}/health`, { signal: controller.signal });
    clearTimeout(timer);
    if (!resp.ok) {
      return { status: 'error', message: `HTTP ${resp.status}: ${resp.statusText}` };
    }
    const json = (await resp.json()) as {
      python?: string;
      device?: string;
      gfpgan?: boolean;
      realesrgan?: boolean;
    };
    return {
      status: 'connected',
      pythonVersion: json.python ?? '3.12',
      device: json.device ?? 'CPU',
      hasGfpgan: Boolean(json.gfpgan),
      hasRealEsrgan: Boolean(json.realesrgan),
    };
  } catch (err) {
    const message = err instanceof Error ? err.message : 'Connection failed';
    return { status: 'error', message };
  }
}

export interface CompanionEnhanceResult {
  canvas: HTMLCanvasElement;
  method: string;
  device: string;
}

export async function enhanceViaCompanion(
  baseUrl: string,
  source: HTMLCanvasElement,
  mode: EnhancementMode,
  scale: 2 | 4,
): Promise<CompanionEnhanceResult> {
  const cleanUrl = baseUrl.trim().replace(/\/+$/, '');
  const blob = await new Promise<Blob>((resolve, reject) => {
    source.toBlob(
      (b) => (b ? resolve(b) : reject(new Error('Failed to encode PNG'))),
      'image/png',
    );
  });

  const modeKey: Record<EnhancementMode, string> = {
    ai_face: 'face',
    ai_hd: 'hd',
    blur_detail: 'deblur',
    old_photo: 'restore',
    portrait: 'portrait',
  };

  const form = new FormData();
  form.append('image', blob, 'input.png');
  form.append('mode', modeKey[mode]);
  form.append('scale', String(scale));

  const resp = await fetch(`${cleanUrl}/enhance`, {
    method: 'POST',
    body: form,
  });

  if (!resp.ok) {
    const text = await resp.text();
    throw new Error(`Companion server error (${resp.status}): ${text || resp.statusText}`);
  }

  const resultBlob = await resp.blob();
  const bitmap = await createImageBitmap(resultBlob);
  const canvas = document.createElement('canvas');
  canvas.width = bitmap.width;
  canvas.height = bitmap.height;
  const ctx = canvas.getContext('2d');
  if (!ctx) throw new Error('Unable to acquire output canvas');
  ctx.drawImage(bitmap, 0, 0);
  bitmap.close();

  return {
    canvas,
    method: resp.headers.get('X-Nexora-Method') ?? 'Python 3.12 Companion',
    device: resp.headers.get('X-Nexora-Device') ?? 'Local PC',
  };
}
