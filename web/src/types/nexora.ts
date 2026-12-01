export type NexoraTab = 'studio' | 'models' | 'specs';

export type EnhancementMode =
  | 'ai_face'
  | 'ai_hd'
  | 'blur_detail'
  | 'old_photo'
  | 'portrait';

export interface ModeMeta {
  id: EnhancementMode;
  title: string;
  shortLabel: string;
  subtitle: string;
  requiresExternalModelForAi: boolean;
}

export const ENHANCEMENT_MODES: ModeMeta[] = [
  {
    id: 'ai_face',
    title: 'AI Face Enhancement',
    shortLabel: 'AI Face',
    subtitle: 'Detect faces and restore facial clarity with GFPGAN when available.',
    requiresExternalModelForAi: true,
  },
  {
    id: 'ai_hd',
    title: 'AI HD Enhancement',
    shortLabel: 'AI HD',
    subtitle: '2× and 4× super-resolution via Real-ESRGAN, distinct from classic resizing.',
    requiresExternalModelForAi: true,
  },
  {
    id: 'blur_detail',
    title: 'Blur & Detail',
    shortLabel: 'Deblur',
    subtitle: 'Reduce moderate blur with edge-aware sharpening that avoids halos.',
    requiresExternalModelForAi: false,
  },
  {
    id: 'old_photo',
    title: 'Old Photo Restoration',
    shortLabel: 'Restore',
    subtitle: 'Recover faded contrast, reduce grain noise, and repair fine scratches.',
    requiresExternalModelForAi: false,
  },
  {
    id: 'portrait',
    title: 'Portrait Enhancement',
    shortLabel: 'Portrait',
    subtitle: 'Enhance facial lighting and clarity while preserving natural skin texture.',
    requiresExternalModelForAi: false,
  },
];

export type EngineType =
  | 'genuine_onnx_ai'
  | 'companion_python_ai'
  | 'computational_dsp'
  | 'conventional_resize';

export interface EngineBadgeMeta {
  badgeText: string;
  isGenuineAi: boolean;
}

export const ENGINE_META: Record<EngineType, EngineBadgeMeta> = {
  genuine_onnx_ai: { badgeText: 'GENUINE AI • ONNX WEB', isGenuineAi: true },
  companion_python_ai: { badgeText: 'GENUINE AI • PYTHON', isGenuineAi: true },
  computational_dsp: { badgeText: 'NON-AI • DSP', isGenuineAi: false },
  conventional_resize: { badgeText: 'NON-AI • RESIZE', isGenuineAi: false },
};

export type ModelId = 'gfpgan_v1.4' | 'realesrgan_x2plus' | 'realesrgan_x4plus';

export interface ModelSpec {
  id: ModelId;
  fileName: string;
  displayName: string;
  purpose: string;
  license: string;
  minRamHint: string;
  inputSpec: string;
}

export const MODEL_SPECS: ModelSpec[] = [
  {
    id: 'gfpgan_v1.4',
    fileName: 'gfpgan_v1.4.onnx',
    displayName: 'GFPGAN v1.4 (Face Restoration)',
    purpose: 'Pretrained face restoration prior for 512×512 aligned face crops.',
    license: 'Apache-2.0 License (TencentARC / GFPGAN)',
    minRamHint: '~170–340 MB weights • 4 GB+ RAM recommended',
    inputSpec: 'NCHW Float32 [1, 3, 512, 512] normalized [-1, 1]',
  },
  {
    id: 'realesrgan_x2plus',
    fileName: 'realesrgan_x2plus.onnx',
    displayName: 'Real-ESRGAN x2plus',
    purpose: '2× learned super-resolution reconstructing fine textures.',
    license: 'BSD-3-Clause License (xinntao / Real-ESRGAN)',
    minRamHint: '~64 MB weights • Tiled inference for low RAM',
    inputSpec: 'NCHW Float32 [1, 3, H, W] normalized [0, 1] → 2×',
  },
  {
    id: 'realesrgan_x4plus',
    fileName: 'realesrgan_x4plus.onnx',
    displayName: 'Real-ESRGAN x4plus',
    purpose: '4× learned super-resolution for low-res prints and crops.',
    license: 'BSD-3-Clause License (xinntao / Real-ESRGAN)',
    minRamHint: '~64 MB weights • Tiled inference (128px tiles)',
    inputSpec: 'NCHW Float32 [1, 3, H, W] normalized [0, 1] → 4×',
  },
];

export type ModelInstallState =
  | { status: 'missing' }
  | { status: 'installed'; sizeBytes: number; importedAt: number };

export interface ModelRecord {
  spec: ModelSpec;
  state: ModelInstallState;
}

export interface Point2D {
  x: number;
  y: number;
}

export interface RectBox {
  left: number;
  top: number;
  right: number;
  bottom: number;
}

export interface DetectedFaceInfo {
  id: number;
  bounds: RectBox;
  leftEye: Point2D | null;
  rightEye: Point2D | null;
  detectorSource: 'Web FaceDetector API' | 'YCbCr Chrominance Analyzer';
}

export interface EnhancementParams {
  upscaleFactor: 2 | 4;
  deblurStrength: number;
  sharpenAmount: number;
  textureThreshold: number;
  fadeRecovery: number;
  denoiseLevel: number;
  scratchRepair: number;
  colorRestore: number;
  portraitLighting: number;
  skinTexturePreserve: number;
  eyeClarity: number;
  faceClarityStrength: number;
}

export const DEFAULT_ENHANCEMENT_PARAMS: EnhancementParams = {
  upscaleFactor: 2,
  deblurStrength: 0.55,
  sharpenAmount: 0.45,
  textureThreshold: 0.35,
  fadeRecovery: 0.70,
  denoiseLevel: 0.45,
  scratchRepair: 0.55,
  colorRestore: 0.50,
  portraitLighting: 0.55,
  skinTexturePreserve: 0.85,
  eyeClarity: 0.45,
  faceClarityStrength: 0.50,
};

export interface EnhancementOutput {
  originalUrl: string;
  enhancedUrl: string;
  enhancedCanvas: HTMLCanvasElement;
  mode: EnhancementMode;
  methodDescription: string;
  engineType: EngineType;
  inputWidth: number;
  inputHeight: number;
  outputWidth: number;
  outputHeight: number;
  elapsedMs: number;
  computeTarget: string;
  facesDetected: number;
  transparencyNote: string;
}

export interface EnginePreferences {
  preferHardwareAcceleration: boolean;
  lowRamTiledMode: boolean;
  useCompanionServer: boolean;
  companionServerUrl: string;
}

export type CompanionHealthState =
  | { status: 'idle' }
  | { status: 'checking' }
  | {
      status: 'connected';
      pythonVersion: string;
      device: string;
      hasGfpgan: boolean;
      hasRealEsrgan: boolean;
    }
  | { status: 'error'; message: string };

export interface SamplePhoto {
  id: 'portrait' | 'vintage' | 'cityscape';
  title: string;
  tag: string;
  url: string;
}

export const SAMPLE_PHOTOS: SamplePhoto[] = [
  {
    id: 'portrait',
    title: 'Studio Portrait',
    tag: 'Face & Skin',
    url: '/samples/sample-portrait.jpg',
  },
  {
    id: 'vintage',
    title: '1970s Archival',
    tag: 'Old Photo',
    url: '/samples/sample-vintage.jpg',
  },
  {
    id: 'cityscape',
    title: 'Twilight Skyline',
    tag: 'Blur & 2×/4×',
    url: '/samples/sample-cityscape.jpg',
  },
];
