import React, { useEffect, useRef, useState } from 'react';
import { ArrowLeftRight, Eye, Upload } from 'lucide-react';
import type { DetectedFaceInfo, EnhancementOutput } from '../types/nexora';
import { ENGINE_META } from '../types/nexora';

interface BeforeAfterViewportProps {
  sourceCanvas: HTMLCanvasElement | null;
  sourceUrl: string | null;
  enhancementOutput: EnhancementOutput | null;
  detectedFaces: DetectedFaceInfo[];
  showFaceOverlay: boolean;
  isProcessing: boolean;
  processingStage: string;
  onDropImageFile: (file: File) => void;
}

export const BeforeAfterViewport: React.FC<BeforeAfterViewportProps> = ({
  sourceCanvas,
  sourceUrl,
  enhancementOutput,
  detectedFaces,
  showFaceOverlay,
  isProcessing,
  processingStage,
  onDropImageFile,
}) => {
  const frameRef = useRef<HTMLDivElement | null>(null);
  const stageRef = useRef<HTMLDivElement | null>(null);
  const overlayCanvasRef = useRef<HTMLCanvasElement | null>(null);

  const [splitFraction, setSplitFraction] = useState(0.5);
  const [isDraggingSplit, setIsDraggingSplit] = useState(false);
  const [peekOriginal, setPeekOriginal] = useState(false);
  const [isDragOverFile, setIsDragOverFile] = useState(false);
  const [stageDims, setStageDims] = useState<{ w: number; h: number }>({ w: 400, h: 300 });

  useEffect(() => {
    setSplitFraction(0.5);
  }, [enhancementOutput]);

  // Compute exact aspect-fit dimensions inside frame so original & 2x/4x enhanced align pixel-for-pixel
  useEffect(() => {
    const updateDims = () => {
      const frame = frameRef.current;
      if (!frame || !sourceCanvas) return;
      const rect = frame.getBoundingClientRect();
      const maxW = Math.max(100, rect.width);
      const maxH = Math.max(100, rect.height);
      const imgAspect = sourceCanvas.width / Math.max(1, sourceCanvas.height);
      const boxAspect = maxW / maxH;
      if (imgAspect > boxAspect) {
        setStageDims({ w: maxW, h: maxW / imgAspect });
      } else {
        setStageDims({ w: maxH * imgAspect, h: maxH });
      }
    };
    updateDims();
    window.addEventListener('resize', updateDims);
    return () => window.removeEventListener('resize', updateDims);
  }, [sourceCanvas]);

  // Draw crisp cyan ML Kit / YCbCr face brackets
  useEffect(() => {
    const canvas = overlayCanvasRef.current;
    if (!canvas || !sourceCanvas) return;
    canvas.width = stageDims.w;
    canvas.height = stageDims.h;
    const ctx = canvas.getContext('2d');
    if (!ctx) return;
    ctx.clearRect(0, 0, canvas.width, canvas.height);

    if (!showFaceOverlay || detectedFaces.length === 0 || isProcessing) return;

    const sx = stageDims.w / Math.max(1, sourceCanvas.width);
    const sy = stageDims.h / Math.max(1, sourceCanvas.height);

    detectedFaces.forEach((face) => {
      const l = face.bounds.left * sx;
      const t = face.bounds.top * sy;
      const r = face.bounds.right * sx;
      const b = face.bounds.bottom * sy;
      const cLen = Math.min(14, (r - l) * 0.25);

      ctx.strokeStyle = 'rgba(56, 189, 248, 0.35)';
      ctx.lineWidth = 1;
      ctx.strokeRect(l, t, r - l, b - t);

      ctx.strokeStyle = '#38BDF8';
      ctx.lineWidth = 2;
      ctx.beginPath();
      // Top-left
      ctx.moveTo(l, t + cLen);
      ctx.lineTo(l, t);
      ctx.lineTo(l + cLen, t);
      // Top-right
      ctx.moveTo(r - cLen, t);
      ctx.lineTo(r, t);
      ctx.lineTo(r, t + cLen);
      // Bottom-left
      ctx.moveTo(l, b - cLen);
      ctx.lineTo(l, b);
      ctx.lineTo(l + cLen, b);
      // Bottom-right
      ctx.moveTo(r - cLen, b);
      ctx.lineTo(r, b);
      ctx.lineTo(r, b - cLen);
      ctx.stroke();
    });
  }, [detectedFaces, showFaceOverlay, isProcessing, stageDims, sourceCanvas]);

  const updateSplitFromPointer = (clientX: number) => {
    const stage = stageRef.current;
    if (!stage) return;
    const rect = stage.getBoundingClientRect();
    if (rect.width <= 0) return;
    const fraction = (clientX - rect.left) / rect.width;
    setSplitFraction(Math.max(0.03, Math.min(0.97, fraction)));
  };

  const handlePointerDown = (e: React.PointerEvent<HTMLDivElement>) => {
    if (!enhancementOutput) return;
    setIsDraggingSplit(true);
    e.currentTarget.setPointerCapture(e.pointerId);
    updateSplitFromPointer(e.clientX);
  };

  const handlePointerMove = (e: React.PointerEvent<HTMLDivElement>) => {
    if (!isDraggingSplit || !enhancementOutput) return;
    updateSplitFromPointer(e.clientX);
  };

  const handlePointerUp = () => {
    setIsDraggingSplit(false);
  };

  const handleDrop = (e: React.DragEvent<HTMLDivElement>) => {
    e.preventDefault();
    setIsDragOverFile(false);
    const file = e.dataTransfer.files?.[0];
    if (file && file.type.startsWith('image/')) {
      onDropImageFile(file);
    }
  };

  const isAi = enhancementOutput
    ? ENGINE_META[enhancementOutput.engineType].isGenuineAi
    : false;

  return (
    <div
      ref={frameRef}
      className={`viewport-frame ${isDragOverFile ? 'drag-over' : ''}`}
      onDragOver={(e) => {
        e.preventDefault();
        setIsDragOverFile(true);
      }}
      onDragLeave={() => setIsDragOverFile(false)}
      onDrop={handleDrop}
      data-testid="comparison-viewport"
    >
      {!sourceUrl ? (
        <div style={{ textAlign: 'center', color: 'var(--text-silver)', padding: 24 }}>
          <Upload size={28} style={{ marginBottom: 8, opacity: 0.7 }} />
          <div style={{ fontSize: 14 }}>Drop an image here or click Upload Photo</div>
        </div>
      ) : (
        <div
          ref={stageRef}
          className="viewport-stage"
          style={{ width: stageDims.w, height: stageDims.h }}
          onPointerDown={handlePointerDown}
          onPointerMove={handlePointerMove}
          onPointerUp={handlePointerUp}
          onPointerCancel={handlePointerUp}
        >
          <img
            src={sourceUrl}
            alt="Original photo"
            className="viewport-img"
            draggable={false}
          />

          {enhancementOutput && !peekOriginal && (
            <img
              src={enhancementOutput.enhancedUrl}
              alt="Enhanced photo"
              className="viewport-img"
              draggable={false}
              style={{
                position: 'absolute',
                inset: 0,
                clipPath: `inset(0 0 0 ${Math.round(splitFraction * 1000) / 10}%)`,
              }}
            />
          )}

          <canvas ref={overlayCanvasRef} className="viewport-overlay-layer" />

          {enhancementOutput && !peekOriginal && (
            <>
              <div
                className="split-divider"
                style={{ left: `${splitFraction * 100}%` }}
              />
              <div
                className="split-handle"
                style={{ left: `${splitFraction * 100}%` }}
                aria-label="Before and after comparison handle"
              >
                <ArrowLeftRight size={18} />
              </div>
            </>
          )}
        </div>
      )}

      {enhancementOutput && (
        <>
          <div className="viewport-badges">
            <span className="badge-mono">
              {peekOriginal ? 'PEEKING ORIGINAL' : 'ORIGINAL'}
            </span>
            {!peekOriginal && (
              <span className={`badge-mono ${isAi ? 'badge-ai' : 'badge-dsp'}`}>
                ENHANCED
              </span>
            )}
          </div>

          <button
            type="button"
            className="peek-btn"
            onPointerDown={() => setPeekOriginal(true)}
            onPointerUp={() => setPeekOriginal(false)}
            onPointerLeave={() => setPeekOriginal(false)}
            onPointerCancel={() => setPeekOriginal(false)}
            data-testid="peek-original-button"
          >
            <Eye size={14} />
            Hold Original
          </button>
        </>
      )}

      {isProcessing && (
        <div className="processing-scrim">
          <div className="processing-card">
            <div className="spinner" />
            <div style={{ fontSize: 13 }}>{processingStage || 'Processing...'}</div>
          </div>
        </div>
      )}
    </div>
  );
};
