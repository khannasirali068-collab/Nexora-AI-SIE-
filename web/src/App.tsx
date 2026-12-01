import React, { useCallback, useEffect, useState } from 'react';
import { FileText, Network, Sparkles } from 'lucide-react';
import {
  DEFAULT_ENHANCEMENT_PARAMS,
  SAMPLE_PHOTOS,
  type CompanionHealthState,
  type DetectedFaceInfo,
  type EnginePreferences,
  type EnhancementMode,
  type EnhancementOutput,
  type EnhancementParams,
  type ModelId,
  type ModelRecord,
  type NexoraTab,
  type SamplePhoto,
} from './types/nexora';
import {
  deleteStoredModel,
  getStoredModelBuffer,
  importOnnxFile,
  inspectStoredModels,
  loadEnginePreferences,
  saveEnginePreferences,
} from './data/modelStore';
import { detectFacesInCanvas } from './engine/faceDetector';
import {
  computationalFaceClarity,
  conventionalLanczosUpscale,
  enhanceBlurAndDetail,
  enhancePortrait,
  restoreOldPhoto,
} from './engine/computationalProcessor';
import {
  restoreFacesWithGfpgan,
  upscaleWithRealEsrgan,
} from './engine/onnxEngine';
import {
  checkCompanionHealth,
  enhanceViaCompanion,
} from './engine/companionClient';
import { StudioScreen } from './components/StudioScreen';
import { ModelsScreen } from './components/ModelsScreen';
import { SpecsScreen } from './components/SpecsScreen';

async function decodeImageToCanvas(
  url: string,
  maxDimension: number,
): Promise<HTMLCanvasElement> {
  const img = await new Promise<HTMLImageElement>((resolve, reject) => {
    const el = new Image();
    el.crossOrigin = 'anonymous';
    el.onload = () => resolve(el);
    el.onerror = () => reject(new Error('Failed to decode image'));
    el.src = url;
  });

  const maxSide = Math.max(img.naturalWidth, img.naturalHeight);
  const scale = maxSide > maxDimension ? maxDimension / maxSide : 1;
  const w = Math.max(1, Math.round(img.naturalWidth * scale));
  const h = Math.max(1, Math.round(img.naturalHeight * scale));

  const canvas = document.createElement('canvas');
  canvas.width = w;
  canvas.height = h;
  const ctx = canvas.getContext('2d', { willReadFrequently: true });
  if (!ctx) throw new Error('Unable to acquire 2D canvas context');
  ctx.drawImage(img, 0, 0, w, h);
  return canvas;
}

export const App: React.FC = () => {
  const [activeTab, setActiveTab] = useState<NexoraTab>('studio');
  const [sourceCanvas, setSourceCanvas] = useState<HTMLCanvasElement | null>(null);
  const [sourceUrl, setSourceUrl] = useState<string | null>(null);
  const [sourceLabel, setSourceLabel] = useState<string>(SAMPLE_PHOTOS[0].title);
  const [selectedSampleId, setSelectedSampleId] = useState<SamplePhoto['id'] | null>(
    SAMPLE_PHOTOS[0].id,
  );
  const [detectedFaces, setDetectedFaces] = useState<DetectedFaceInfo[]>([]);
  const [isDetectingFaces, setIsDetectingFaces] = useState(false);
  const [showFaceOverlay, setShowFaceOverlay] = useState(true);

  const [activeMode, setActiveMode] = useState<EnhancementMode>('ai_face');
  const [params, setParams] = useState<EnhancementParams>(DEFAULT_ENHANCEMENT_PARAMS);
  const [enhancementOutput, setEnhancementOutput] = useState<EnhancementOutput | null>(
    null,
  );
  const [isProcessing, setIsProcessing] = useState(false);
  const [processingStage, setProcessingStage] = useState('');

  const [modelRecords, setModelRecords] = useState<ModelRecord[]>([]);
  const [importingModelId, setImportingModelId] = useState<ModelId | null>(null);
  const [preferences, setPreferences] = useState<EnginePreferences>(() =>
    loadEnginePreferences(),
  );
  const [companionHealth, setCompanionHealth] = useState<CompanionHealthState>({
    status: 'idle',
  });
  const [toast, setToast] = useState<string | null>(null);

  const showToast = useCallback((message: string) => {
    setToast(message);
  }, []);

  useEffect(() => {
    if (!toast) return;
    const t = setTimeout(() => setToast(null), 3500);
    return () => clearTimeout(t);
  }, [toast]);

  const refreshModels = useCallback(async () => {
    const records = await inspectStoredModels();
    setModelRecords(records);
  }, []);

  useEffect(() => {
    refreshModels();
  }, [refreshModels]);

  const loadFromUrl = useCallback(
    async (
      url: string,
      label: string,
      sampleId: SamplePhoto['id'] | null,
      revokeAfterDecode: boolean,
    ) => {
      try {
        const maxDim = preferences.lowRamTiledMode ? 960 : 1280;
        const canvas = await decodeImageToCanvas(url, maxDim);
        const normalizedUrl = canvas.toDataURL('image/png');
        if (revokeAfterDecode) URL.revokeObjectURL(url);

        setSourceCanvas(canvas);
        setSourceUrl(normalizedUrl);
        setSourceLabel(label);
        setSelectedSampleId(sampleId);
        setEnhancementOutput(null);
        setDetectedFaces([]);
        setIsDetectingFaces(true);

        const faces = await detectFacesInCanvas(canvas);
        setDetectedFaces(faces);
        setIsDetectingFaces(false);
      } catch (err) {
        setIsDetectingFaces(false);
        showToast(err instanceof Error ? err.message : 'Could not load image');
      }
    },
    [preferences.lowRamTiledMode, showToast],
  );

  useEffect(() => {
    loadFromUrl(SAMPLE_PHOTOS[0].url, SAMPLE_PHOTOS[0].title, SAMPLE_PHOTOS[0].id, false);
    // Initial sample load only
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);

  const handleSelectSample = (sample: SamplePhoto) => {
    loadFromUrl(sample.url, sample.title, sample.id, false);
  };

  const handleUploadFile = (file: File) => {
    const objectUrl = URL.createObjectURL(file);
    loadFromUrl(objectUrl, file.name, null, true);
  };

  const handleUpdatePreferences = (
    updater: (prev: EnginePreferences) => EnginePreferences,
  ) => {
    setPreferences((prev) => {
      const next = updater(prev);
      saveEnginePreferences(next);
      return next;
    });
  };

  const handleRunEnhancement = async (explicitNonAiPreview: boolean) => {
    if (!sourceCanvas || !sourceUrl) return;
    setIsProcessing(true);
    setProcessingStage('Initializing pipeline...');
    const t0 = performance.now();

    try {
      let output: EnhancementOutput;

      if (activeMode === 'ai_face') {
        if (explicitNonAiPreview) {
          const resCanvas = await computationalFaceClarity(
            sourceCanvas,
            detectedFaces,
            params.faceClarityStrength,
            setProcessingStage,
          );
          output = {
            originalUrl: sourceUrl,
            enhancedUrl: resCanvas.toDataURL('image/png'),
            enhancedCanvas: resCanvas,
            mode: activeMode,
            methodDescription: 'Face-Masked Local Contrast (Non-AI DSP)',
            engineType: 'computational_dsp',
            inputWidth: sourceCanvas.width,
            inputHeight: sourceCanvas.height,
            outputWidth: resCanvas.width,
            outputHeight: resCanvas.height,
            elapsedMs: Math.round(performance.now() - t0),
            computeTarget: 'Browser CPU (DSP)',
            facesDetected: detectedFaces.length,
            transparencyNote:
              'GFPGAN weights not active. Executed transparent non-AI local clarity using detected face bounds.',
          };
        } else {
          if (detectedFaces.length === 0) {
            throw new Error(
              'No faces detected in this photo. Try a portrait or switch to Blur & Detail / Portrait mode.',
            );
          }
          const gfpganBuf = await getStoredModelBuffer('gfpgan_v1.4');
          if (gfpganBuf) {
            const res = await restoreFacesWithGfpgan(
              sourceCanvas,
              detectedFaces,
              gfpganBuf,
              preferences.preferHardwareAcceleration,
              setProcessingStage,
            );
            output = {
              originalUrl: sourceUrl,
              enhancedUrl: res.canvas.toDataURL('image/png'),
              enhancedCanvas: res.canvas,
              mode: activeMode,
              methodDescription: 'GFPGAN v1.4 Pretrained Face Prior (ONNX Web)',
              engineType: 'genuine_onnx_ai',
              inputWidth: sourceCanvas.width,
              inputHeight: sourceCanvas.height,
              outputWidth: res.canvas.width,
              outputHeight: res.canvas.height,
              elapsedMs: Math.round(performance.now() - t0),
              computeTarget: res.computeTarget,
              facesDetected: detectedFaces.length,
              transparencyNote: `Restored ${detectedFaces.length} face(s) with GFPGAN v1.4 and feathered blending. Generative priors cannot guarantee exact identity preservation.`,
            };
          } else if (preferences.useCompanionServer) {
            setProcessingStage('Sending to local Python 3.12 Companion...');
            const res = await enhanceViaCompanion(
              preferences.companionServerUrl,
              sourceCanvas,
              activeMode,
              1 as 2,
            );
            output = {
              originalUrl: sourceUrl,
              enhancedUrl: res.canvas.toDataURL('image/png'),
              enhancedCanvas: res.canvas,
              mode: activeMode,
              methodDescription: res.method,
              engineType: 'companion_python_ai',
              inputWidth: sourceCanvas.width,
              inputHeight: sourceCanvas.height,
              outputWidth: res.canvas.width,
              outputHeight: res.canvas.height,
              elapsedMs: Math.round(performance.now() - t0),
              computeTarget: res.device,
              facesDetected: detectedFaces.length,
              transparencyNote:
                'Processed via local Python 3.12 GFPGAN server. Generative restoration approximates detail and never claims perfect identity preservation.',
            };
          } else {
            throw new Error(
              'GFPGAN weights (gfpgan_v1.4.onnx) are missing. Import weights in Models tab or run Non-AI Clarity.',
            );
          }
        }
      } else if (activeMode === 'ai_hd') {
        const scale = params.upscaleFactor;
        if (explicitNonAiPreview) {
          const resCanvas = await conventionalLanczosUpscale(
            sourceCanvas,
            scale,
            preferences.lowRamTiledMode,
            setProcessingStage,
          );
          output = {
            originalUrl: sourceUrl,
            enhancedUrl: resCanvas.toDataURL('image/png'),
            enhancedCanvas: resCanvas,
            mode: activeMode,
            methodDescription: `Conventional ${scale}× Lanczos-3 Resampling`,
            engineType: 'conventional_resize',
            inputWidth: sourceCanvas.width,
            inputHeight: sourceCanvas.height,
            outputWidth: resCanvas.width,
            outputHeight: resCanvas.height,
            elapsedMs: Math.round(performance.now() - t0),
            computeTarget: 'Browser CPU (Separable Kernel)',
            facesDetected: detectedFaces.length,
            transparencyNote: `Conventional mathematical interpolation (${scale}× Lanczos-3). Unlike Real-ESRGAN AI, it does not synthesize new micro-textures.`,
          };
        } else {
          const targetId: ModelId =
            scale === 4 ? 'realesrgan_x4plus' : 'realesrgan_x2plus';
          const modelBuf = await getStoredModelBuffer(targetId);
          if (modelBuf) {
            const res = await upscaleWithRealEsrgan(
              sourceCanvas,
              scale,
              modelBuf,
              preferences.preferHardwareAcceleration,
              preferences.lowRamTiledMode,
              setProcessingStage,
            );
            output = {
              originalUrl: sourceUrl,
              enhancedUrl: res.canvas.toDataURL('image/png'),
              enhancedCanvas: res.canvas,
              mode: activeMode,
              methodDescription: `Real-ESRGAN ${scale}× AI Super-Resolution`,
              engineType: 'genuine_onnx_ai',
              inputWidth: sourceCanvas.width,
              inputHeight: sourceCanvas.height,
              outputWidth: res.canvas.width,
              outputHeight: res.canvas.height,
              elapsedMs: Math.round(performance.now() - t0),
              computeTarget: res.computeTarget,
              facesDetected: detectedFaces.length,
              transparencyNote: `Genuine tiled neural super-resolution (${scale}×) reconstructing high-frequency textures.`,
            };
          } else if (preferences.useCompanionServer) {
            setProcessingStage(`Upscaling ${scale}× on Python 3.12 Companion...`);
            const res = await enhanceViaCompanion(
              preferences.companionServerUrl,
              sourceCanvas,
              activeMode,
              scale,
            );
            output = {
              originalUrl: sourceUrl,
              enhancedUrl: res.canvas.toDataURL('image/png'),
              enhancedCanvas: res.canvas,
              mode: activeMode,
              methodDescription: res.method,
              engineType: 'companion_python_ai',
              inputWidth: sourceCanvas.width,
              inputHeight: sourceCanvas.height,
              outputWidth: res.canvas.width,
              outputHeight: res.canvas.height,
              elapsedMs: Math.round(performance.now() - t0),
              computeTarget: res.device,
              facesDetected: detectedFaces.length,
              transparencyNote: `Genuine ${scale}× AI super-resolution executed on local Python 3.12 server.`,
            };
          } else {
            throw new Error(
              `Real-ESRGAN ${scale}× weights are missing. Import .onnx in Models tab or use ${scale}× Lanczos Resize.`,
            );
          }
        }
      } else if (activeMode === 'blur_detail') {
        const resCanvas = await enhanceBlurAndDetail(
          sourceCanvas,
          params,
          setProcessingStage,
        );
        output = {
          originalUrl: sourceUrl,
          enhancedUrl: resCanvas.toDataURL('image/png'),
          enhancedCanvas: resCanvas,
          mode: activeMode,
          methodDescription: 'Deconvolution Residual + Edge-Masked Sharpening',
          engineType: 'computational_dsp',
          inputWidth: sourceCanvas.width,
          inputHeight: sourceCanvas.height,
          outputWidth: resCanvas.width,
          outputHeight: resCanvas.height,
          elapsedMs: Math.round(performance.now() - t0),
          computeTarget: 'Browser CPU (DSP)',
          facesDetected: detectedFaces.length,
          transparencyNote:
            'Controlled non-AI deblur & sharpening with gradient threshold masking to preserve natural textures and avoid halos.',
        };
      } else if (activeMode === 'old_photo') {
        const resCanvas = await restoreOldPhoto(
          sourceCanvas,
          params,
          setProcessingStage,
        );
        output = {
          originalUrl: sourceUrl,
          enhancedUrl: resCanvas.toDataURL('image/png'),
          enhancedCanvas: resCanvas,
          mode: activeMode,
          methodDescription: 'Histogram Stretch + Scratch Median + Bilateral Denoise',
          engineType: 'computational_dsp',
          inputWidth: sourceCanvas.width,
          inputHeight: sourceCanvas.height,
          outputWidth: resCanvas.width,
          outputHeight: resCanvas.height,
          elapsedMs: Math.round(performance.now() - t0),
          computeTarget: 'Browser CPU (DSP)',
          facesDetected: detectedFaces.length,
          transparencyNote:
            'Multi-stage archival restoration. Original photograph remains preserved in memory for instant comparison.',
        };
      } else {
        const resCanvas = await enhancePortrait(
          sourceCanvas,
          detectedFaces,
          params,
          setProcessingStage,
        );
        output = {
          originalUrl: sourceUrl,
          enhancedUrl: resCanvas.toDataURL('image/png'),
          enhancedCanvas: resCanvas,
          mode: activeMode,
          methodDescription: 'Face-Aware Frequency Separation',
          engineType: 'computational_dsp',
          inputWidth: sourceCanvas.width,
          inputHeight: sourceCanvas.height,
          outputWidth: resCanvas.width,
          outputHeight: resCanvas.height,
          elapsedMs: Math.round(performance.now() - t0),
          computeTarget: 'Browser Face Analyzer + DSP',
          facesDetected: detectedFaces.length,
          transparencyNote:
            'Separates lighting from high-frequency skin pores to lift facial clarity without plastic skin smoothing or altering identity.',
        };
      }

      setEnhancementOutput(output);
    } catch (err) {
      showToast(err instanceof Error ? err.message : 'Enhancement failed');
    } finally {
      setIsProcessing(false);
      setProcessingStage('');
    }
  };

  const handleDownload = () => {
    if (!enhancementOutput) return;
    enhancementOutput.enhancedCanvas.toBlob((blob) => {
      if (!blob) {
        showToast('Failed to export PNG');
        return;
      }
      const url = URL.createObjectURL(blob);
      const a = document.createElement('a');
      a.href = url;
      a.download = `Nexora_${enhancementOutput.mode}_${Date.now()}.png`;
      document.body.appendChild(a);
      a.click();
      a.remove();
      URL.revokeObjectURL(url);
      showToast('Downloaded enhanced PNG');
    }, 'image/png');
  };

  const handleShare = async () => {
    if (!enhancementOutput || typeof navigator.share !== 'function') return;
    enhancementOutput.enhancedCanvas.toBlob(async (blob) => {
      if (!blob) return;
      const file = new File([blob], `Nexora_${enhancementOutput.mode}.png`, {
        type: 'image/png',
      });
      try {
        await navigator.share({
          title: 'Nexora Enhanced Photo',
          files: [file],
        });
      } catch {
        // User canceled share dialog
      }
    }, 'image/png');
  };

  const handleImportModel = async (id: ModelId, file: File) => {
    setImportingModelId(id);
    try {
      const updated = await importOnnxFile(id, file);
      setModelRecords(updated);
      showToast(`Installed ${id} into browser storage`);
    } catch (err) {
      showToast(err instanceof Error ? err.message : 'Invalid ONNX file');
    } finally {
      setImportingModelId(null);
    }
  };

  const handleDeleteModel = async (id: ModelId) => {
    const updated = await deleteStoredModel(id);
    setModelRecords(updated);
    showToast(`Removed ${id}`);
  };

  const handleTestCompanion = async () => {
    setCompanionHealth({ status: 'checking' });
    const res = await checkCompanionHealth(preferences.companionServerUrl);
    setCompanionHealth(res);
  };

  const missingCount = modelRecords.filter((m) => m.state.status === 'missing').length;

  const navItems: Array<{
    id: NexoraTab;
    label: string;
    icon: React.ReactNode;
    badge?: number;
  }> = [
    { id: 'studio', label: 'Studio', icon: <Sparkles size={20} /> },
    {
      id: 'models',
      label: 'Models',
      icon: <Network size={20} />,
      badge: missingCount > 0 ? missingCount : undefined,
    },
    { id: 'specs', label: 'Specs', icon: <FileText size={20} /> },
  ];

  return (
    <div className="nexora-shell">
      {/* Desktop Rail */}
      <aside className="nexora-rail" aria-label="Primary Navigation">
        <div className="nexora-rail-brand">
          <img src="/nexora-logo.png" alt="Nexora" className="nexora-rail-logo" />
        </div>
        {navItems.map((item) => (
          <button
            key={item.id}
            type="button"
            className={`nexora-nav-item ${activeTab === item.id ? 'active' : ''}`}
            onClick={() => setActiveTab(item.id)}
            data-testid={`rail-${item.id}`}
          >
            {item.icon}
            <span>{item.label}</span>
            {item.badge !== undefined && (
              <span className="nexora-nav-badge">{item.badge}</span>
            )}
          </button>
        ))}
      </aside>

      {/* Main Content */}
      <main className="nexora-main">
        {activeTab === 'studio' && (
          <StudioScreen
            sourceCanvas={sourceCanvas}
            sourceUrl={sourceUrl}
            sourceLabel={sourceLabel}
            selectedSampleId={selectedSampleId}
            detectedFaces={detectedFaces}
            isDetectingFaces={isDetectingFaces}
            showFaceOverlay={showFaceOverlay}
            activeMode={activeMode}
            params={params}
            enhancementOutput={enhancementOutput}
            isProcessing={isProcessing}
            processingStage={processingStage}
            modelRecords={modelRecords}
            preferences={preferences}
            companionHealth={companionHealth}
            onUploadFile={handleUploadFile}
            onSelectSample={handleSelectSample}
            onSelectMode={setActiveMode}
            onToggleFaceOverlay={() => setShowFaceOverlay((v) => !v)}
            onResetOriginal={() => setEnhancementOutput(null)}
            onRunEnhancement={handleRunEnhancement}
            onUpdateParams={(updater) => setParams(updater)}
            onDownload={handleDownload}
            onShare={handleShare}
            onNavigateToModels={() => setActiveTab('models')}
          />
        )}

        {activeTab === 'models' && (
          <ModelsScreen
            modelRecords={modelRecords}
            importingModelId={importingModelId}
            preferences={preferences}
            companionHealth={companionHealth}
            onRefreshModels={refreshModels}
            onImportModel={handleImportModel}
            onDeleteModel={handleDeleteModel}
            onUpdatePreferences={handleUpdatePreferences}
            onTestCompanion={handleTestCompanion}
          />
        )}

        {activeTab === 'specs' && <SpecsScreen onCopied={showToast} />}
      </main>

      {/* Mobile Bottom Navigation */}
      <nav className="nexora-bottom-nav" aria-label="Mobile Navigation">
        {navItems.map((item) => (
          <button
            key={item.id}
            type="button"
            className={`nexora-nav-item ${activeTab === item.id ? 'active' : ''}`}
            onClick={() => setActiveTab(item.id)}
            data-testid={`nav-${item.id}`}
          >
            {item.icon}
            <span>{item.label}</span>
            {item.badge !== undefined && (
              <span className="nexora-nav-badge">{item.badge}</span>
            )}
          </button>
        ))}
      </nav>

      {toast && (
        <div className="toast" role="status">
          {toast}
        </div>
      )}
    </div>
  );
};

export default App;
