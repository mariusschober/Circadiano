// Port of data/AppDatabase.kt — Room → Dexie (IndexedDB).
import Dexie, { type EntityTable } from 'dexie';
import { Duration, Instant } from '../core/joda';
import { SignalType, type UserSignal } from '../core/models';

export interface UserSignalRow {
  id: number;
  type: string;
  recordedAtEpochMillis: number;
  numericValue: number | null;
  textValue: string | null;
}

export interface ForecastCacheRow {
  cacheKey: string;
  payload: string;
  fetchedAtEpochMillis: number;
}

const db = new Dexie('circadiano') as Dexie & {
  user_signals: EntityTable<UserSignalRow, 'id'>;
  forecast_cache: EntityTable<ForecastCacheRow, 'cacheKey'>;
};

db.version(1).stores({
  user_signals: '++id, type, recordedAtEpochMillis',
  forecast_cache: 'cacheKey',
});

export { db };

const RETENTION = () => Instant.now().minus(Duration.ofDays(30)).toEpochMilli();

export async function recentSignals(): Promise<UserSignal[]> {
  const cutoff = RETENTION();
  const rows = await db.user_signals.where('recordedAtEpochMillis').aboveOrEqual(0).sortBy('recordedAtEpochMillis');
  return rows
    .filter((r) => r.recordedAtEpochMillis >= cutoff)
    .map((r) => ({
      id: r.id,
      type: r.type as SignalType,
      recordedAt: Instant.ofEpochMilli(r.recordedAtEpochMillis),
      numericValue: r.numericValue,
      textValue: r.textValue,
    }));
}

export async function addSignal(
  type: SignalType,
  numericValue: number | null = null,
  textValue: string | null = null,
  at: Instant = Instant.now(),
): Promise<void> {
  await db.user_signals.add({
    id: 0,
    type,
    recordedAtEpochMillis: at.toEpochMilli(),
    numericValue,
    textValue,
  });
  await db.user_signals.where('recordedAtEpochMillis').below(RETENTION()).delete();
}

export async function deleteAllSignals(): Promise<void> {
  await db.user_signals.clear();
}

export async function cacheGet(key: string): Promise<ForecastCacheRow | undefined> {
  return db.forecast_cache.get(key);
}

export async function cachePut(row: ForecastCacheRow): Promise<void> {
  await db.forecast_cache.put(row);
}

export async function cacheClear(): Promise<void> {
  await db.forecast_cache.clear();
}
