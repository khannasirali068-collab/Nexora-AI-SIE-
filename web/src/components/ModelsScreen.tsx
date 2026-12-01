import React, { useRef, useState } from 'react';
import {
  AlertTriangle,
  CheckCircle2,
  Cpu,
  Monitor,
  RefreshCw,
  Trash2,
  Upload,
} from 'lucide-react';
import type {
  CompanionHealthState,
  EnginePreferences,
  ModelId,
  ModelRecord,
} from '../types/nexora';

interface ModelsScreenProps {
  modelRecords: ModelRecord[];
  importingModelId: ModelId | null;
  preferences: EnginePreferences;
  companionHealth: CompanionHealthState;
  onRefreshModels: () => void;
  onImportModel: (id: ModelId, file: File) => void;
  onDeleteModel: (id: ModelId) => void;
  onUpdatePreferences: (updater: (prev: EnginePreferences) => EnginePreferences) => void;
  onTestCompanion: () => void;
}

export const ModelsScreen: React.FC<ModelsScreenProps> = ({
  modelRecords,
  importingModelId,
  preferences,
  companionHealth,
  onRefreshModels,
  onImportModel,
  onDeleteModel,
  onUpdatePreferences,
  onTestCompanion,
}) => {
  const fileInputRef = useRef<HTMLInputElement | null>(null);
  const [pendingModelId, setPendingModelId] = useState<ModelId | null>(null);

  return (
    <div className="page-container">
      <input
        ref={fileInputRef}
        type="file"
        accept=".onnx"
        style={{ display: 'none' }}
        onChange={(e) => {
          const file = e.target.files?.[0];
          const target = pendingModelId;
          setPendingModelId(null);
          if (file && target) onImportModel(target, file);
          e.target.value = '';
        }}
      />

      <div className="page-header">
        <div>
          <h1 className="page-title">AI Model Management</h1>
          <p className="muted-text" style={{ margin: '4px 0 0' }}>
            Inspect browser-stored ONNX weights (IndexedDB) or connect a local Python 3.12 engine.
          </p>
        </div>
        <button
          type="button"
          className="btn btn-icon"
          onClick={onRefreshModels}
          title="Rescan stored weights"
          data-testid="refresh-models-btn"
        >
          <RefreshCw size={18} style={{ color: 'var(--amber)' }} />
        </button>
      </div>

      <div className="card" style={{ background: 'var(--bg-slate-elevated)' }}>
        <strong style={{ color: 'var(--amber)', fontSize: 13.5 }}>
          Strict AI Honesty Policy
        </strong>
        <p className="muted-text" style={{ margin: '6px 0 0' }}>
          Nexora verifies genuine pretrained weights before enabling AI Face or AI HD modes.
          Missing weights are never masked behind basic sharpening or bicubic resizing. Blur &amp;
          Detail, Old Photo Restoration, and Portrait Enhancement remain 100% functional offline
          in your browser using transparent computational DSP.
        </p>
      </div>

      <div className="cards-grid">
        {modelRecords.map((record) => {
          const installed = record.state.status === 'installed';
          const isImporting = importingModelId === record.spec.id;
          const sizeLabel =
            record.state.status === 'installed'
              ? `${(record.state.sizeBytes / (1024 * 1024)).toFixed(1)} MB`
              : 'Missing';

          return (
            <div
              key={record.spec.id}
              className="card"
              style={{
                display: 'flex',
                flexDirection: 'column',
                gap: 10,
                borderColor: installed ? 'rgba(34, 197, 94, 0.45)' : undefined,
              }}
              data-testid={`model-card-${record.spec.id}`}
            >
              <div className="telemetry-row">
                <div>
                  <div style={{ fontWeight: 700, fontSize: 14.5 }}>
                    {record.spec.displayName}
                  </div>
                  <div className="mono-text" style={{ color: 'var(--cyan)' }}>
                    {record.spec.fileName}
                  </div>
                </div>

                <span
                  className="badge-mono"
                  style={{
                    display: 'inline-flex',
                    alignItems: 'center',
                    gap: 5,
                    background: installed ? 'var(--emerald-dim)' : 'var(--rose-dim)',
                    color: installed ? 'var(--emerald)' : 'var(--rose)',
                  }}
                >
                  {installed ? <CheckCircle2 size={13} /> : <AlertTriangle size={13} />}
                  {installed ? `INSTALLED (${sizeLabel})` : 'MISSING'}
                </span>
              </div>

              <div className="muted-text">{record.spec.purpose}</div>
              <div className="mono-text" style={{ color: 'var(--text-silver)' }}>
                Tensor: {record.spec.inputSpec}
              </div>
              <div className="muted-text" style={{ fontSize: 12 }}>
                {record.spec.minRamHint} • {record.spec.license}
              </div>

              {!installed && (
                <div
                  style={{
                    background: 'var(--bg-slate-elevated)',
                    padding: 10,
                    borderRadius: 10,
                    fontSize: 12,
                    color: 'var(--text-silver)',
                  }}
                >
                  Setup: Export or download <code>{record.spec.fileName}</code>, then import
                  it to store privately in your browser&apos;s IndexedDB.
                </div>
              )}

              <div style={{ display: 'flex', gap: 8, marginTop: 'auto' }}>
                <button
                  type="button"
                  className="btn btn-primary"
                  style={{ flex: 1 }}
                  disabled={isImporting}
                  onClick={() => {
                    setPendingModelId(record.spec.id);
                    fileInputRef.current?.click();
                  }}
                  data-testid={`import-${record.spec.id}-btn`}
                >
                  <Upload size={16} />
                  {isImporting
                    ? 'Validating ONNX...'
                    : installed
                      ? 'Replace .onnx'
                      : 'Import .onnx'}
                </button>
                {installed && (
                  <button
                    type="button"
                    className="btn btn-icon"
                    onClick={() => onDeleteModel(record.spec.id)}
                    title="Delete stored model"
                    data-testid={`delete-${record.spec.id}-btn`}
                  >
                    <Trash2 size={16} style={{ color: 'var(--rose)' }} />
                  </button>
                )}
              </div>
            </div>
          );
        })}
      </div>

      {/* Compute & Memory Constraints */}
      <div className="card" style={{ display: 'flex', flexDirection: 'column', gap: 14 }}>
        <div style={{ display: 'flex', alignItems: 'center', gap: 8 }}>
          <Cpu size={18} style={{ color: 'var(--cyan)' }} />
          <h2 style={{ margin: 0, fontFamily: 'var(--font-display)', fontSize: 17 }}>
            Compute &amp; Memory Constraints
          </h2>
        </div>

        <div className="switch-row">
          <div>
            <div style={{ fontWeight: 600, fontSize: 14 }}>
              Hardware Acceleration (WebGPU when supported)
            </div>
            <div className="muted-text">
              Uses browser WebGPU ONNX provider when available; falls back automatically to CPU
              WASM.
            </div>
          </div>
          <label className="toggle-switch">
            <input
              type="checkbox"
              checked={preferences.preferHardwareAcceleration}
              onChange={(e) =>
                onUpdatePreferences((p) => ({
                  ...p,
                  preferHardwareAcceleration: e.target.checked,
                }))
              }
            />
            <span className="toggle-track" />
          </label>
        </div>

        <hr style={{ border: 0, borderTop: '1px solid var(--border-slate)', margin: 0 }} />

        <div className="switch-row">
          <div>
            <div style={{ fontWeight: 600, fontSize: 14 }}>
              Low-RAM Tiled Execution (CPU Safe)
            </div>
            <div className="muted-text">
              Caps working edges &amp; processes Real-ESRGAN in 128px tiles to protect limited
              browser RAM.
            </div>
          </div>
          <label className="toggle-switch">
            <input
              type="checkbox"
              checked={preferences.lowRamTiledMode}
              onChange={(e) =>
                onUpdatePreferences((p) => ({ ...p, lowRamTiledMode: e.target.checked }))
              }
            />
            <span className="toggle-track" />
          </label>
        </div>
      </div>

      {/* Local Windows 10 / Python 3.12 Companion */}
      <div className="card" style={{ display: 'flex', flexDirection: 'column', gap: 12 }}>
        <div style={{ display: 'flex', alignItems: 'center', gap: 8 }}>
          <Monitor size={18} style={{ color: 'var(--amber)' }} />
          <h2 style={{ margin: 0, fontFamily: 'var(--font-display)', fontSize: 17 }}>
            Local Windows 10 / Python 3.12 Engine
          </h2>
        </div>

        <div className="muted-text">
          Optional zero-cost local companion: run GFPGAN &amp; Real-ESRGAN on your Windows 10 PC
          (Python 3.12 CPU or DirectML/CUDA GPU) with zero paid cloud APIs.
        </div>

        <input
          type="url"
          className="text-input"
          value={preferences.companionServerUrl}
          onChange={(e) =>
            onUpdatePreferences((p) => ({ ...p, companionServerUrl: e.target.value }))
          }
          placeholder="http://127.0.0.1:8000"
          aria-label="Companion Server URL"
        />

        <div className="telemetry-row">
          <button
            type="button"
            className="btn"
            onClick={onTestCompanion}
            data-testid="test-companion-btn"
          >
            Test /health
          </button>

          <span
            className="muted-text"
            style={{
              color:
                companionHealth.status === 'connected'
                  ? 'var(--emerald)'
                  : companionHealth.status === 'error'
                    ? 'var(--rose)'
                    : 'var(--text-silver)',
            }}
          >
            {companionHealth.status === 'idle' && 'Not tested'}
            {companionHealth.status === 'checking' && 'Checking connection...'}
            {companionHealth.status === 'connected' &&
              `Connected (Py ${companionHealth.pythonVersion}, ${companionHealth.device}) • GFPGAN:${companionHealth.hasGfpgan} ESRGAN:${companionHealth.hasRealEsrgan}`}
            {companionHealth.status === 'error' && companionHealth.message}
          </span>
        </div>

        <div className="switch-row">
          <div>
            <div style={{ fontWeight: 600, fontSize: 14 }}>
              Route AI Face &amp; AI HD to Companion
            </div>
            <div className="muted-text">
              Used when browser .onnx weights are not imported locally.
            </div>
          </div>
          <label className="toggle-switch">
            <input
              type="checkbox"
              checked={preferences.useCompanionServer}
              onChange={(e) =>
                onUpdatePreferences((p) => ({
                  ...p,
                  useCompanionServer: e.target.checked,
                }))
              }
            />
            <span className="toggle-track" />
          </label>
        </div>
      </div>
    </div>
  );
};
