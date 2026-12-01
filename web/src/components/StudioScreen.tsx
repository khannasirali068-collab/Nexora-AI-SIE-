import React, { useRef } from 'react';
import {
  AlertTriangle,
  Download,
  Focus,
  ImagePlus,
  Info,
  RotateCcw,
  ScanFace,
  Share2,
  SlidersHorizontal,
  Sparkles,
  Tv,
  UserCheck,
  Wand2,
} from 'lucide-react';
import {
  ENGINE_META,
  ENHANCEMENT_MODES,
  SAMPLE_PHOTOS,
  type CompanionHealthState,
  type DetectedFaceInfo,
  type EnginePreferences,
  type EnhancementMode,
  type EnhancementOutput,
  type EnhancementParams,
  type ModelRecord,
  type SamplePhoto,
} from '../types/nexora';
import { BeforeAfterViewport } from './BeforeAfterViewport';

interface StudioScreenProps {
  sourceCanvas: HTMLCanvasElement | null;
  sourceUrl: string | null;
  sourceLabel: string;
  selectedSampleId: SamplePhoto['id'] | null;
  detectedFaces: DetectedFaceInfo[];
  isDetectingFaces: boolean;
  showFaceOverlay: boolean;
  activeMode: EnhancementMode;
  params: EnhancementParams;
  enhancementOutput: EnhancementOutput | null;
  isProcessing: boolean;
  processingStage: string;
  modelRecords: ModelRecord[];
  preferences: EnginePreferences;
  companionHealth: CompanionHealthState;
  onUploadFile: (file: File) => void;
  onSelectSample: (sample: SamplePhoto) => void;
  onSelectMode: (mode: EnhancementMode) => void;
  onToggleFaceOverlay: () => void;
  onResetOriginal: () => void;
  onRunEnhancement: (explicitNonAiPreview: boolean) => void;
  onUpdateParams: (updater: (prev: EnhancementParams) => EnhancementParams) => void;
  onDownload: () => void;
  onShare: () => void;
  onNavigateToModels: () => void;
}

export const StudioScreen: React.FC<StudioScreenProps> = ({
  sourceCanvas,
  sourceUrl,
  sourceLabel,
  selectedSampleId,
  detectedFaces,
  isDetectingFaces,
  showFaceOverlay,
  activeMode,
  params,
  enhancementOutput,
  isProcessing,
  processingStage,
  modelRecords,
  preferences,
  companionHealth,
  onUploadFile,
  onSelectSample,
  onSelectMode,
  onToggleFaceOverlay,
  onResetOriginal,
  onRunEnhancement,
  onUpdateParams,
  onDownload,
  onShare,
  onNavigateToModels,
}) => {
  const fileInputRef = useRef<HTMLInputElement | null>(null);
  const activeModeMeta =
    ENHANCEMENT_MODES.find((m) => m.id === activeMode) ?? ENHANCEMENT_MODES[0];

  const isModelInstalled = (id: string) =>
    modelRecords.some((r) => r.spec.id === id && r.state.status === 'installed');

  const gfpganInstalled = isModelInstalled('gfpgan_v1.4');
  const esrganId = params.upscaleFactor === 4 ? 'realesrgan_x4plus' : 'realesrgan_x2plus';
  const esrganInstalled = isModelInstalled(esrganId);
  const companionConnected = companionHealth.status === 'connected';
  const companionHasGfpgan =
    preferences.useCompanionServer &&
    companionConnected &&
    companionHealth.hasGfpgan;
  const companionHasEsrgan =
    preferences.useCompanionServer &&
    companionConnected &&
    companionHealth.hasRealEsrgan;

  const modeIcon = (mode: EnhancementMode) => {
    switch (mode) {
      case 'ai_face':
        return <ScanFace size={16} />;
      case 'ai_hd':
        return <Tv size={16} />;
      case 'blur_detail':
        return <Sparkles size={16} />;
      case 'old_photo':
        return <Wand2 size={16} />;
      case 'portrait':
        return <UserCheck size={16} />;
    }
  };

  return (
    <div>
      {/* Hidden File Input */}
      <input
        ref={fileInputRef}
        type="file"
        accept="image/*"
        style={{ display: 'none' }}
        onChange={(e) => {
          const file = e.target.files?.[0];
          if (file) onUploadFile(file);
          e.target.value = '';
        }}
      />

      {/* Top Studio Header */}
      <header className="studio-header">
        <div className="brand-lockup">
          <img src="/nexora-logo.png" alt="Nexora logo" className="brand-logo-mobile" />
          <div>
            <div className="brand-title-row">
              <h1 className="brand-title">NEXORA</h1>
              <span className="brand-pill">STUDIO</span>
            </div>
            <p className="brand-sub">Smart Image Lab • Transparent Enhancement</p>
          </div>
        </div>

        <div className="header-actions">
          <button
            type="button"
            className={`btn btn-icon ${showFaceOverlay ? 'btn-active-cyan' : ''}`}
            onClick={onToggleFaceOverlay}
            title={`Toggle face detection reticle (${detectedFaces.length} detected)`}
            data-testid="toggle-face-overlay-btn"
          >
            <Focus size={18} />
          </button>

          {enhancementOutput && (
            <>
              <button
                type="button"
                className="btn btn-icon"
                onClick={onResetOriginal}
                title="Reset to original photo"
                data-testid="reset-original-btn"
              >
                <RotateCcw size={18} />
              </button>
              {typeof navigator !== 'undefined' && typeof navigator.share === 'function' && (
                <button
                  type="button"
                  className="btn btn-icon"
                  onClick={onShare}
                  title="Share enhanced photo"
                  data-testid="share-photo-btn"
                >
                  <Share2 size={18} />
                </button>
              )}
              <button
                type="button"
                className="btn btn-primary"
                onClick={onDownload}
                data-testid="export-photo-btn"
              >
                <Download size={16} />
                Download PNG
              </button>
            </>
          )}

          <button
            type="button"
            className="btn"
            onClick={() => fileInputRef.current?.click()}
            data-testid="upload-photo-btn"
          >
            <ImagePlus size={16} />
            Upload Photo
          </button>
        </div>
      </header>

      <div className="studio-grid">
        {/* Left: Samples + Comparison Viewport + Telemetry */}
        <section className="studio-left">
          <div className="chips-row">
            {SAMPLE_PHOTOS.map((sample) => (
              <button
                key={sample.id}
                type="button"
                className={`chip ${selectedSampleId === sample.id ? 'selected' : ''}`}
                onClick={() => onSelectSample(sample)}
                data-testid={`sample-chip-${sample.id}`}
              >
                {sample.title} · {sample.tag}
              </button>
            ))}
            {selectedSampleId === null && (
              <span className="chip chip-custom">{sourceLabel}</span>
            )}
          </div>

          <BeforeAfterViewport
            sourceCanvas={sourceCanvas}
            sourceUrl={sourceUrl}
            enhancementOutput={enhancementOutput}
            detectedFaces={detectedFaces}
            showFaceOverlay={showFaceOverlay}
            isProcessing={isProcessing}
            processingStage={processingStage}
            onDropImageFile={onUploadFile}
          />

          {/* Telemetry Summary Card */}
          <div className="card" data-testid="telemetry-summary-bar">
            {!enhancementOutput ? (
              <div style={{ display: 'flex', flexDirection: 'column', gap: 6 }}>
                <div className="telemetry-row">
                  <span className="mono-text">
                    SOURCE:{' '}
                    {sourceCanvas
                      ? `${sourceCanvas.width}×${sourceCanvas.height} px`
                      : 'No image'}
                  </span>
                  <span
                    className="mono-text"
                    style={{
                      color:
                        detectedFaces.length > 0 ? 'var(--cyan)' : 'var(--text-silver)',
                    }}
                  >
                    {isDetectingFaces
                      ? 'SCANNING FACES...'
                      : `${detectedFaces.length} FACE(S) DETECTED`}
                  </span>
                </div>
                <div className="muted-text">
                  Drag &amp; drop any photo above or select an enhancement mode to compare
                  Original vs Enhanced.
                </div>
              </div>
            ) : (
              <div style={{ display: 'flex', flexDirection: 'column', gap: 8 }}>
                <div className="telemetry-row">
                  <span
                    className={`badge-mono ${
                      ENGINE_META[enhancementOutput.engineType].isGenuineAi
                        ? 'badge-ai'
                        : 'badge-dsp'
                    }`}
                  >
                    {ENGINE_META[enhancementOutput.engineType].badgeText}
                  </span>
                  <span className="mono-text">
                    {enhancementOutput.inputWidth}×{enhancementOutput.inputHeight} →{' '}
                    {enhancementOutput.outputWidth}×{enhancementOutput.outputHeight} px
                  </span>
                </div>
                <div className="telemetry-row">
                  <strong style={{ fontSize: 13 }}>
                    {enhancementOutput.methodDescription}
                  </strong>
                  <span className="mono-text" style={{ color: 'var(--text-silver)' }}>
                    {enhancementOutput.elapsedMs} ms • {enhancementOutput.computeTarget}
                  </span>
                </div>
                <div className="muted-text">{enhancementOutput.transparencyNote}</div>
              </div>
            )}
          </div>
        </section>

        {/* Right: Mode Selector + Contextual Controls */}
        <section className="studio-right">
          <div className="mode-strip" role="tablist" aria-label="Enhancement Modes">
            {ENHANCEMENT_MODES.map((m) => (
              <button
                key={m.id}
                type="button"
                role="tab"
                aria-selected={activeMode === m.id}
                className={`mode-pill ${activeMode === m.id ? 'active' : ''}`}
                onClick={() => onSelectMode(m.id)}
                data-testid={`mode-tab-${m.id}`}
              >
                {modeIcon(m.id)}
                {m.shortLabel}
              </button>
            ))}
          </div>

          <div className="card" style={{ display: 'flex', flexDirection: 'column', gap: 14 }}>
            <div>
              <h2 style={{ margin: 0, fontFamily: 'var(--font-display)', fontSize: 17 }}>
                {activeModeMeta.title}
              </h2>
              <p className="muted-text" style={{ margin: '4px 0 0' }}>
                {activeModeMeta.subtitle}
              </p>
            </div>

            <hr style={{ border: 0, borderTop: '1px solid var(--border-slate)', margin: 0 }} />

            {activeMode === 'ai_face' && (
              <>
                <div
                  className={`status-banner ${
                    gfpganInstalled || companionHasGfpgan ? 'ready' : 'missing'
                  }`}
                  onClick={() => {
                    if (!gfpganInstalled && !companionHasGfpgan) onNavigateToModels();
                  }}
                >
                  {gfpganInstalled || companionHasGfpgan ? (
                    <Info size={18} style={{ flexShrink: 0, marginTop: 1 }} />
                  ) : (
                    <AlertTriangle size={18} style={{ flexShrink: 0, marginTop: 1 }} />
                  )}
                  <div>
                    <strong style={{ fontSize: 13 }}>
                      {gfpganInstalled
                        ? 'GFPGAN v1.4 ONNX ready in browser'
                        : companionHasGfpgan
                          ? 'Local Python 3.12 GFPGAN Companion ready'
                          : 'GFPGAN Face Model Missing (gfpgan_v1.4.onnx)'}
                    </strong>
                    {!gfpganInstalled && !companionHasGfpgan && (
                      <p>
                        Nexora never disguises basic filters as AI. Import gfpgan_v1.4.onnx or
                        connect a local Python 3.12 engine in Models.
                      </p>
                    )}
                  </div>
                </div>

                <div className="telemetry-row">
                  <span
                    className="mono-text"
                    style={{
                      color:
                        detectedFaces.length > 0 ? 'var(--cyan)' : 'var(--rose)',
                    }}
                  >
                    Faces Detected: {detectedFaces.length}
                  </span>
                  <span className="muted-text">Natural identity &amp; tone priority</span>
                </div>

                {gfpganInstalled || companionHasGfpgan ? (
                  <button
                    type="button"
                    className="btn btn-cyan"
                    disabled={isProcessing || !sourceCanvas}
                    onClick={() => onRunEnhancement(false)}
                    data-testid="run-ai-face-btn"
                  >
                    Restore Faces with GFPGAN AI
                  </button>
                ) : (
                  <>
                    <SliderControl
                      label="Non-AI Face Clarity Preview"
                      value={params.faceClarityStrength}
                      onChange={(v) =>
                        onUpdateParams((p) => ({ ...p, faceClarityStrength: v }))
                      }
                    />
                    <div style={{ display: 'grid', gridTemplateColumns: '1fr 1fr', gap: 10 }}>
                      <button
                        type="button"
                        className="btn btn-ghost"
                        onClick={onNavigateToModels}
                      >
                        Setup GFPGAN
                      </button>
                      <button
                        type="button"
                        className="btn"
                        disabled={isProcessing || !sourceCanvas}
                        onClick={() => onRunEnhancement(true)}
                        data-testid="run-non-ai-face-btn"
                      >
                        Non-AI Clarity
                      </button>
                    </div>
                  </>
                )}

                <DisclaimerRow text="AI restoration reconstructs plausible facial details from learned priors and preserves natural expression where possible, but never guarantees exact identity preservation." />
              </>
            )}

            {activeMode === 'ai_hd' && (
              <>
                <div className="scale-grid">
                  {([2, 4] as const).map((factor) => (
                    <button
                      key={factor}
                      type="button"
                      className={`scale-card ${params.upscaleFactor === factor ? 'active' : ''}`}
                      onClick={() =>
                        onUpdateParams((p) => ({ ...p, upscaleFactor: factor }))
                      }
                      data-testid={`upscale-${factor}x-btn`}
                    >
                      <div style={{ fontWeight: 700, fontSize: 15 }}>{factor}× Upscale</div>
                      <div className="muted-text" style={{ fontSize: 11.5 }}>
                        {factor === 2 ? 'Balanced Detail' : 'Max Print Resolution'}
                      </div>
                    </button>
                  ))}
                </div>

                <div
                  className={`status-banner ${
                    esrganInstalled || companionHasEsrgan ? 'ready' : 'missing'
                  }`}
                  onClick={() => {
                    if (!esrganInstalled && !companionHasEsrgan) onNavigateToModels();
                  }}
                >
                  {esrganInstalled || companionHasEsrgan ? (
                    <Info size={18} style={{ flexShrink: 0, marginTop: 1 }} />
                  ) : (
                    <AlertTriangle size={18} style={{ flexShrink: 0, marginTop: 1 }} />
                  )}
                  <div>
                    <strong style={{ fontSize: 13 }}>
                      {esrganInstalled
                        ? `Real-ESRGAN ${params.upscaleFactor}× ONNX ready`
                        : companionHasEsrgan
                          ? 'Local Python 3.12 Real-ESRGAN ready'
                          : `Real-ESRGAN ${params.upscaleFactor}× Missing`}
                    </strong>
                    {!esrganInstalled && !companionHasEsrgan && (
                      <p>
                        AI super-resolution synthesizes fine textures using neural priors,
                        whereas conventional Lanczos-3 resizing only interpolates existing pixels.
                      </p>
                    )}
                  </div>
                </div>

                <div style={{ display: 'grid', gridTemplateColumns: '1fr 1fr', gap: 10 }}>
                  {esrganInstalled || companionHasEsrgan ? (
                    <button
                      type="button"
                      className="btn btn-cyan"
                      disabled={isProcessing || !sourceCanvas}
                      onClick={() => onRunEnhancement(false)}
                      data-testid="run-ai-hd-btn"
                    >
                      AI {params.upscaleFactor}× Super-Res
                    </button>
                  ) : (
                    <button
                      type="button"
                      className="btn btn-ghost"
                      onClick={onNavigateToModels}
                    >
                      Setup AI Model
                    </button>
                  )}

                  <button
                    type="button"
                    className="btn"
                    disabled={isProcessing || !sourceCanvas}
                    onClick={() => onRunEnhancement(true)}
                    data-testid="run-conventional-resize-btn"
                  >
                    {params.upscaleFactor}× Lanczos Resize
                  </button>
                </div>
              </>
            )}

            {activeMode === 'blur_detail' && (
              <>
                <SliderControl
                  label="Moderate Deblur"
                  value={params.deblurStrength}
                  onChange={(v) => onUpdateParams((p) => ({ ...p, deblurStrength: v }))}
                />
                <SliderControl
                  label="Controlled Sharpening"
                  value={params.sharpenAmount}
                  onChange={(v) => onUpdateParams((p) => ({ ...p, sharpenAmount: v }))}
                />
                <SliderControl
                  label="Texture Protection (Anti-Halo)"
                  value={params.textureThreshold}
                  onChange={(v) => onUpdateParams((p) => ({ ...p, textureThreshold: v }))}
                />
                <button
                  type="button"
                  className="btn btn-primary"
                  disabled={isProcessing || !sourceCanvas}
                  onClick={() => onRunEnhancement(false)}
                  data-testid="run-deblur-btn"
                >
                  <SlidersHorizontal size={16} />
                  Enhance Blur &amp; Detail
                </button>
              </>
            )}

            {activeMode === 'old_photo' && (
              <>
                <SliderControl
                  label="Fade & Contrast Recovery"
                  value={params.fadeRecovery}
                  onChange={(v) => onUpdateParams((p) => ({ ...p, fadeRecovery: v }))}
                />
                <SliderControl
                  label="Scratch & Dust Repair"
                  value={params.scratchRepair}
                  onChange={(v) => onUpdateParams((p) => ({ ...p, scratchRepair: v }))}
                />
                <SliderControl
                  label="Grain Noise Reduction"
                  value={params.denoiseLevel}
                  onChange={(v) => onUpdateParams((p) => ({ ...p, denoiseLevel: v }))}
                />
                <SliderControl
                  label="Aging Cast Neutralization"
                  value={params.colorRestore}
                  onChange={(v) => onUpdateParams((p) => ({ ...p, colorRestore: v }))}
                />
                <div style={{ display: 'flex', gap: 10 }}>
                  {enhancementOutput && (
                    <button
                      type="button"
                      className="btn btn-ghost"
                      onClick={onResetOriginal}
                    >
                      Original
                    </button>
                  )}
                  <button
                    type="button"
                    className="btn btn-primary"
                    style={{ flex: 1 }}
                    disabled={isProcessing || !sourceCanvas}
                    onClick={() => onRunEnhancement(false)}
                    data-testid="run-restore-btn"
                  >
                    Restore Archival Photo
                  </button>
                </div>
              </>
            )}

            {activeMode === 'portrait' && (
              <>
                <SliderControl
                  label="Facial Lighting Fill"
                  value={params.portraitLighting}
                  onChange={(v) => onUpdateParams((p) => ({ ...p, portraitLighting: v }))}
                />
                <SliderControl
                  label="Natural Skin Texture Preserve"
                  value={params.skinTexturePreserve}
                  onChange={(v) =>
                    onUpdateParams((p) => ({ ...p, skinTexturePreserve: v }))
                  }
                />
                <SliderControl
                  label="Eye & Lash Micro-Clarity"
                  value={params.eyeClarity}
                  onChange={(v) => onUpdateParams((p) => ({ ...p, eyeClarity: v }))}
                />
                <button
                  type="button"
                  className="btn btn-primary"
                  disabled={isProcessing || !sourceCanvas}
                  onClick={() => onRunEnhancement(false)}
                  data-testid="run-portrait-btn"
                >
                  Enhance Portrait Naturally
                </button>
                <DisclaimerRow text="Frequency separation protects natural skin pores and avoids plastic smoothing or altering facial features." />
              </>
            )}
          </div>
        </section>
      </div>
    </div>
  );
};

interface SliderControlProps {
  label: string;
  value: number;
  onChange: (value: number) => void;
}

const SliderControl: React.FC<SliderControlProps> = ({ label, value, onChange }) => (
  <div className="slider-group">
    <div className="slider-header">
      <span>{label}</span>
      <span className="slider-value">{Math.round(value * 100)}%</span>
    </div>
    <input
      type="range"
      min={0}
      max={1}
      step={0.01}
      value={value}
      onChange={(e) => onChange(parseFloat(e.target.value))}
      className="range-input"
    />
  </div>
);

const DisclaimerRow: React.FC<{ text: string }> = ({ text }) => (
  <div style={{ display: 'flex', alignItems: 'flex-start', gap: 7 }}>
    <Info size={14} style={{ color: 'var(--text-silver)', flexShrink: 0, marginTop: 2 }} />
    <span className="muted-text" style={{ fontSize: 11.5 }}>
      {text}
    </span>
  </div>
);
