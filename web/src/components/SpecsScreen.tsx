import React from 'react';
import { Copy, Cpu, Scale, ShieldCheck, Terminal } from 'lucide-react';

interface SpecsScreenProps {
  onCopied: (message: string) => void;
}

const WINDOWS_PYTHON_SETUP = `# Windows 10 + Python 3.12 Local Nexora Companion (Zero Paid APIs)
python -m venv nexora_env
nexora_env\\Scripts\\activate
pip install fastapi uvicorn python-multipart pillow numpy onnxruntime
# Optional GPU on Windows 10 (AMD/Intel/NVIDIA): pip install onnxruntime-directml
# Optional PyTorch models: pip install gfpgan realesrgan basicsr
uvicorn nexora_server:app --host 0.0.0.0 --port 8000`;

export const SpecsScreen: React.FC<SpecsScreenProps> = ({ onCopied }) => {
  const handleCopy = async () => {
    try {
      await navigator.clipboard.writeText(WINDOWS_PYTHON_SETUP);
      onCopied('Copied Windows 10 / Python 3.12 setup commands');
    } catch {
      onCopied('Clipboard access blocked by browser');
    }
  };

  return (
    <div className="page-container">
      <div>
        <h1 className="page-title">Capabilities, Licensing &amp; Specs</h1>
        <p className="muted-text" style={{ margin: '4px 0 0' }}>
          Transparent architecture across browser execution and Windows 10 / Python 3.12.
        </p>
      </div>

      <div className="card" style={{ display: 'flex', flexDirection: 'column', gap: 12 }}>
        <div style={{ display: 'flex', alignItems: 'center', gap: 8 }}>
          <ShieldCheck size={18} style={{ color: 'var(--cyan)' }} />
          <h2 style={{ margin: 0, fontFamily: 'var(--font-display)', fontSize: 17 }}>
            Transparent AI vs Computational DSP
          </h2>
        </div>

        <SpecItem
          title="AI Face Enhancement"
          body="Detects faces using browser FaceDetector API or deterministic YCbCr chrominance region analysis, and executes GFPGAN v1.4 (.onnx in browser or local Python 3.12) when available. Preserves natural identity, face shape, skin tone, and expression where possible without ever claiming perfect identity preservation."
        />
        <SpecItem
          title="AI HD Enhancement (2× / 4×)"
          body="Uses Real-ESRGAN (x2plus / x4plus) for neural super-resolution when weights are supplied. Conventional 2× / 4× Lanczos-3 mathematical resizing is strictly separated and clearly labeled Non-AI."
        />
        <SpecItem
          title="Blur & Detail, Old Photo Restoration, Portrait Enhancement"
          body="Always available offline in the browser with zero external models via deconvolution residual sharpening with anti-halo edge masking, percentile fade recovery + outlier median scratch repair + bilateral denoising, and face-aware frequency separation."
        />
      </div>

      <div className="card" style={{ display: 'flex', flexDirection: 'column', gap: 12 }}>
        <div style={{ display: 'flex', alignItems: 'center', gap: 8 }}>
          <Terminal size={18} style={{ color: 'var(--amber)' }} />
          <h2 style={{ margin: 0, fontFamily: 'var(--font-display)', fontSize: 17 }}>
            Windows 10 &amp; Python 3.12 Companion Setup
          </h2>
        </div>

        <p className="muted-text" style={{ margin: 0 }}>
          Run a zero-cost local inference engine on Windows 10 with Python 3.12 (CPU-only
          supported; optional DirectML/CUDA GPU acceleration). No paid APIs required.
        </p>

        <pre className="code-block">{WINDOWS_PYTHON_SETUP}</pre>

        <div>
          <button
            type="button"
            className="btn"
            onClick={handleCopy}
            data-testid="copy-python-setup-btn"
          >
            <Copy size={15} />
            Copy Windows 10 / Python 3.12 Setup
          </button>
        </div>
      </div>

      <div className="cards-grid">
        <div className="card" style={{ display: 'flex', flexDirection: 'column', gap: 10 }}>
          <div style={{ display: 'flex', alignItems: 'center', gap: 8 }}>
            <Cpu size={18} style={{ color: 'var(--cyan)' }} />
            <h2 style={{ margin: 0, fontFamily: 'var(--font-display)', fontSize: 17 }}>
              Hardware &amp; Limited-RAM Constraints
            </h2>
          </div>
          <SpecItem
            title="CPU-Only & Limited RAM"
            body="Browser ONNX inference uses 128px tiled cropping in Low-RAM mode and safely caps working dimensions; Windows 10 CPU execution runs in under 4 GB RAM."
          />
          <SpecItem
            title="Optional GPU Acceleration"
            body="Browser uses WebGPU ONNX provider when supported with automatic WASM fallback; Windows 10 supports DirectML (AMD/Intel/NVIDIA) or CUDA."
          />
        </div>

        <div className="card" style={{ display: 'flex', flexDirection: 'column', gap: 10 }}>
          <div style={{ display: 'flex', alignItems: 'center', gap: 8 }}>
            <Scale size={18} style={{ color: 'var(--amber)' }} />
            <h2 style={{ margin: 0, fontFamily: 'var(--font-display)', fontSize: 17 }}>
              Open Model Licensing
            </h2>
          </div>
          <SpecItem
            title="GFPGAN v1.4"
            body="Apache-2.0 License (TencentARC). Used for blind face restoration; weights supplied separately by user."
          />
          <SpecItem
            title="Real-ESRGAN (x2plus / x4plus)"
            body="BSD-3-Clause License (xinntao). Used for 2× / 4× super-resolution; weights supplied separately by user."
          />
          <SpecItem
            title="ONNX Runtime Web"
            body="MIT License (Microsoft). Executes user-imported .onnx graphs locally inside the browser."
          />
        </div>
      </div>
    </div>
  );
};

const SpecItem: React.FC<{ title: string; body: string }> = ({ title, body }) => (
  <div>
    <div style={{ fontWeight: 600, fontSize: 13.5, marginBottom: 2 }}>{title}</div>
    <div className="muted-text">{body}</div>
  </div>
);
