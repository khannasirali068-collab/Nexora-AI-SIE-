# Nexora Smart Image Lab (Web)

Responsive React + TypeScript + Vite web application for **Nexora Smart Image Lab**, preserving Nexora's Obsidian & Amber Darkroom UI, transparent AI vs. non-AI capability reporting, interactive before/after comparison, and local/browser enhancement pipelines.

## Features
- **Real Image Upload & Export**: Drag-and-drop or file picker upload (`PNG`, `JPG`, `WEBP`), three pre-bundled studio sample photos, and lossless PNG download.
- **Interactive Before/After Comparison**: Mouse & touch split-slider, Hold-to-Peek Original toggle, face detection bounding reticles, and live processing telemetry.
- **Offline Computational DSP Modes**:
  - **Blur & Detail**: Deconvolution residual + edge-masked unsharp sharpening with anti-halo clamping.
  - **Old Photo Restoration**: Outlier-median scratch/dust repair, bilateral denoise, 1%–99% percentile histogram fade recovery, and white-balance neutralization.
  - **Portrait Enhancement**: Face-aware frequency separation preserving natural skin pores without plastic smoothing.
  - **Conventional 2× / 4× Lanczos-3 Resizing**: Strictly distinguished from AI super-resolution.
- **Genuine ONNX Runtime Web & Optional Python 3.12 Companion**:
  - Import `gfpgan_v1.4.onnx`, `realesrgan_x2plus.onnx`, or `realesrgan_x4plus.onnx` into browser IndexedDB for WebGPU/WASM execution, or connect a local Windows 10 / Python 3.12 server.

## Run Locally
```bash
npm install
npm run dev
```

## Production Build (Vercel / Netlify)
```bash
npm install
npm run build
```
Deploy the `web/` directory directly on **Vercel** (`vercel.json` included) or **Netlify** (`netlify.toml` included), with build command `npm run build` and output directory `dist`.
