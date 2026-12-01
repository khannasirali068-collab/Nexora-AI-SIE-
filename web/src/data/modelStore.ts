import {
  MODEL_SPECS,
  type EnginePreferences,
  type ModelId,
  type ModelRecord,
} from '../types/nexora';
import { validateOnnxBuffer } from '../engine/onnxEngine';

const DB_NAME = 'nexora_model_store';
const STORE_NAME = 'onnx_weights';
const PREFS_KEY = 'nexora_engine_prefs_v1';

interface StoredModelEntry {
  id: ModelId;
  buffer: ArrayBuffer;
  sizeBytes: number;
  importedAt: number;
}

function openDb(): Promise<IDBDatabase> {
  return new Promise((resolve, reject) => {
    const req = indexedDB.open(DB_NAME, 1);
    req.onupgradeneeded = () => {
      const db = req.result;
      if (!db.objectStoreNames.contains(STORE_NAME)) {
        db.createObjectStore(STORE_NAME, { keyPath: 'id' });
      }
    };
    req.onsuccess = () => resolve(req.result);
    req.onerror = () => reject(req.error);
  });
}

export async function inspectStoredModels(): Promise<ModelRecord[]> {
  try {
    const db = await openDb();
    const tx = db.transaction(STORE_NAME, 'readonly');
    const store = tx.objectStore(STORE_NAME);
    const allEntries = await new Promise<StoredModelEntry[]>((resolve, reject) => {
      const req = store.getAll();
      req.onsuccess = () => resolve(req.result as StoredModelEntry[]);
      req.onerror = () => reject(req.error);
    });
    db.close();

    const byId = new Map(allEntries.map((e) => [e.id, e]));
    return MODEL_SPECS.map((spec) => {
      const found = byId.get(spec.id);
      if (found && found.sizeBytes > 1024) {
        return {
          spec,
          state: {
            status: 'installed',
            sizeBytes: found.sizeBytes,
            importedAt: found.importedAt,
          },
        };
      }
      return { spec, state: { status: 'missing' } };
    });
  } catch {
    return MODEL_SPECS.map((spec) => ({ spec, state: { status: 'missing' } }));
  }
}

export async function getStoredModelBuffer(id: ModelId): Promise<ArrayBuffer | null> {
  try {
    const db = await openDb();
    const tx = db.transaction(STORE_NAME, 'readonly');
    const store = tx.objectStore(STORE_NAME);
    const entry = await new Promise<StoredModelEntry | undefined>((resolve, reject) => {
      const req = store.get(id);
      req.onsuccess = () => resolve(req.result as StoredModelEntry | undefined);
      req.onerror = () => reject(req.error);
    });
    db.close();
    return entry?.buffer ?? null;
  } catch {
    return null;
  }
}

export async function importOnnxFile(id: ModelId, file: File): Promise<ModelRecord[]> {
  const buffer = await file.arrayBuffer();
  await validateOnnxBuffer(buffer);

  const db = await openDb();
  const tx = db.transaction(STORE_NAME, 'readwrite');
  const store = tx.objectStore(STORE_NAME);
  const entry: StoredModelEntry = {
    id,
    buffer,
    sizeBytes: buffer.byteLength,
    importedAt: Date.now(),
  };
  await new Promise<void>((resolve, reject) => {
    const req = store.put(entry);
    req.onsuccess = () => resolve();
    req.onerror = () => reject(req.error);
  });
  db.close();
  return inspectStoredModels();
}

export async function deleteStoredModel(id: ModelId): Promise<ModelRecord[]> {
  const db = await openDb();
  const tx = db.transaction(STORE_NAME, 'readwrite');
  const store = tx.objectStore(STORE_NAME);
  await new Promise<void>((resolve, reject) => {
    const req = store.delete(id);
    req.onsuccess = () => resolve();
    req.onerror = () => reject(req.error);
  });
  db.close();
  return inspectStoredModels();
}

const DEFAULT_PREFS: EnginePreferences = {
  preferHardwareAcceleration: true,
  lowRamTiledMode: true,
  useCompanionServer: false,
  companionServerUrl: 'http://127.0.0.1:8000',
};

export function loadEnginePreferences(): EnginePreferences {
  try {
    const raw = localStorage.getItem(PREFS_KEY);
    if (!raw) return DEFAULT_PREFS;
    return { ...DEFAULT_PREFS, ...(JSON.parse(raw) as Partial<EnginePreferences>) };
  } catch {
    return DEFAULT_PREFS;
  }
}

export function saveEnginePreferences(prefs: EnginePreferences): void {
  try {
    localStorage.setItem(PREFS_KEY, JSON.stringify(prefs));
  } catch {
    // Ignore quota errors
  }
}
