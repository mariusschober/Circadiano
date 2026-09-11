// Port of ui/AppViewModel.kt — MutableStateFlow → zustand store.
import { create } from 'zustand';
import { Instant, ZoneId, ZonedDateTime } from '../core/joda';
import type {
  CircadianWindows,
  LocationSnapshot,
  MarineSnapshot,
  NextWindowEvent,
  PackDaySummary,
  ProtocolRule,
  Recommendation,
  RelativeReminder,
  SolarSnapshot,
  SpectralWindows,
  UserSignal,
  WeatherSnapshot,
} from '../core/models';
import { LocationSource, PolarState, SignalType } from '../core/models';
import { type FastingProtocol, SleepScheduleMode } from '../core/planner';
import { SolarCalculator } from '../core/solar';
import { timezoneFallbackCurrent } from '../core/timezone';
import { loadWeather, loadMarine } from '../data/forecast';
import { requestApproximateLocation } from '../data/geolocation';
import { searchPlaces as searchPlacesApi, type PlaceResult } from '../data/places';
import { addSignal, deleteAllSignals, recentSignals } from '../data/db';
import { loadKruseV1 } from '../data/protocol';
import {
  type AppPreferences,
  ThemePreference,
  loadPreferences,
  prefs,
} from '../data/preferences';
import { buildCircadianoState } from './stateBuilder';
import { fireDueReminders, type FiredEvent } from './reminderRunner';

const ALLOW_UNREVIEWED_PROTOCOL = false;

export interface CircadianoStore {
  now: ZonedDateTime;
  location: LocationSnapshot;
  solar: SolarSnapshot;
  spectral: SpectralWindows;
  windows: CircadianWindows;
  weather: WeatherSnapshot | null;
  weatherLoading: boolean;
  weatherError: string | null;
  marine: MarineSnapshot | null;
  marineLoading: boolean;
  signals: UserSignal[];
  recommendation: Recommendation | null;
  nextWindowEvent: NextWindowEvent | null;
  preferences: AppPreferences;
  refreshing: boolean;
  protocolRules: ProtocolRule[];
  packSummary: PackDaySummary;
  placeResults: PlaceResult[];
  placeSearchLoading: boolean;
  placeSearchError: string | null;
  preferencesLoaded: boolean;
  showMorningCheckIn: boolean;
  openSignalSheetRequest: boolean;
  openRouteRequest: string | null;
  nextWakeAt: ZonedDateTime | null;
  nextTransitionAt: ZonedDateTime | null;
  firedReminders: FiredEvent[];
  missedEvents: FiredEvent[];

  refreshForecast: (force?: boolean) => Promise<void>;
  updateLocation: (location: LocationSnapshot) => void;
  requestDeviceLocation: () => Promise<void>;
  setTheme: (theme: ThemePreference) => void;
  setFastingProtocol: (protocol: FastingProtocol) => void;
  setRecommendationsEnabled: (enabled: boolean) => void;
  setProtocolEnabled: (enabled: boolean) => void;
  setFirstMealOffset: (minutes: number) => void;
  setFastingStarted: (value: Instant | null) => void;
  setWakeAlarm: (enabled: boolean, soundUri: string | null) => void;
  setPreferredSleepHours: (hours: number) => void;
  setSleepSchedule: (
    mode: SleepScheduleMode,
    wakeOffsetMinutes: number,
    fixedBedMinuteOfDay: number,
    preferredSleepHours: number,
  ) => void;
  applyRecommendedSleepSchedule: () => void;
  searchPlaces: (query: string) => Promise<void>;
  choosePlace: (place: PlaceResult) => void;
  saveReminder: (value: RelativeReminder) => void;
  deleteReminder: (id: string) => void;
  logSignal: (type: SignalType, numeric?: number | null, text?: string | null, at?: Instant) => Promise<void>;
  completeMorningCheckIn: () => void;
  skipMorningCheckIn: () => void;
  dismissMorningCheckIn: () => void;
  offerMorningCheckInIfNeeded: () => void;
  consumeLaunchRequest: (openSignalSheet: boolean, openRoute: string | null) => void;
  clearSignalSheetRequest: () => void;
  clearRouteRequest: () => void;
  deletePersonalData: () => Promise<void>;
  recompute: (locationOverride?: LocationSnapshot | null) => void;
  tick: () => void;
  reloadSignals: () => Promise<void>;
}

// Module-scope copies of async data the ViewModel kept as fields.
let weatherCache: WeatherSnapshot | null = null;
let marineCache: MarineSnapshot | null = null;
let signalsCache: UserSignal[] = [];
let allProtocolRules: ProtocolRule[] = [];
let lastForecastLocation: string | null = null;
let refreshInFlight: Promise<void> | null = null;

function initialState(): Pick<
  CircadianoStore,
  'now' | 'location' | 'solar' | 'spectral' | 'windows' | 'nextWakeAt' | 'nextTransitionAt'
> {
  const fallback = timezoneFallbackCurrent();
  const now = ZonedDateTime.now(ZoneId.of(fallback.timeZoneId));
  const solar = new SolarCalculator().calculate(now.toLocalDate(), fallback, now.toInstant());
  const built = buildCircadianoState(loadPreferences(), [], null, null, [], ALLOW_UNREVIEWED_PROTOCOL, fallback);
  return {
    now,
    location: built.location,
    solar,
    spectral: built.spectral,
    windows: built.windows,
    nextWakeAt: built.nextWakeAt,
    nextTransitionAt: built.nextTransitionAt,
  };
}

export const useAppStore = create<CircadianoStore>()((set, get) => ({
  ...initialState(),
  weather: null,
  weatherLoading: true,
  weatherError: null,
  marine: null,
  marineLoading: true,
  signals: [],
  recommendation: null,
  nextWindowEvent: null,
  preferences: loadPreferences(),
  refreshing: false,
  protocolRules: [],
  packSummary: { enabled: false, disclaimer: '', active: [], upcoming: [], inputSnapshot: [] },
  placeResults: [],
  placeSearchLoading: false,
  placeSearchError: null,
  preferencesLoaded: false,
  showMorningCheckIn: false,
  openSignalSheetRequest: false,
  openRouteRequest: null,
  firedReminders: [],
  missedEvents: [],

  recompute(locationOverride = null) {
    const built = buildCircadianoState(
      get().preferences,
      signalsCache,
      weatherCache,
      marineCache,
      allProtocolRules,
      ALLOW_UNREVIEWED_PROTOCOL,
      locationOverride ?? get().location,
    );
    set({
      now: built.now,
      location: built.location,
      solar: built.solar,
      spectral: built.spectral,
      windows: built.windows,
      weather: built.weather,
      marine: built.marine,
      signals: built.signals,
      recommendation: built.recommendation,
      nextWindowEvent: built.nextWindowEvent,
      preferences: built.preferences,
      protocolRules: built.protocolRules,
      packSummary: built.packSummary,
      nextWakeAt: built.nextWakeAt,
      nextTransitionAt: built.nextTransitionAt,
    });
    const locationKey = `${get().location.latitude},${get().location.longitude}`;
    if (lastForecastLocation !== locationKey) {
      lastForecastLocation = locationKey;
      void get().refreshForecast(false);
    }
  },

  async reloadSignals() {
    signalsCache = await recentSignals();
  },

  async refreshForecast(force = true) {
    const location = get().location;
    if (refreshInFlight) return refreshInFlight;
    set({ refreshing: true, weatherLoading: weatherCache === null, marineLoading: marineCache === null });
    refreshInFlight = (async () => {
      const [weatherResult, marineResult] = await Promise.allSettled([
        loadWeather(location, force),
        loadMarine(location, force),
      ]);
      if (weatherResult.status === 'fulfilled') weatherCache = weatherResult.value;
      if (marineResult.status === 'fulfilled') marineCache = marineResult.value;
      const forecastFailed = weatherResult.status === 'rejected' && weatherCache === null;
      set({
        refreshing: false,
        weatherLoading: false,
        marineLoading: false,
        weatherError: forecastFailed ? 'Forecast unavailable' : null,
      });
      get().recompute();
      refreshInFlight = null;
    })();
    return refreshInFlight;
  },

  updateLocation(location) {
    prefs.setLocation(location);
    lastForecastLocation = null;
    set({ preferences: loadPreferences() });
    get().recompute(location);
  },

  async requestDeviceLocation() {
    try {
      const location = await requestApproximateLocation();
      get().updateLocation(location);
    } catch {
      set({ placeSearchError: 'Location unavailable' });
    }
  },

  setTheme(theme) {
    prefs.setTheme(theme);
    set({ preferences: loadPreferences() });
  },
  setFastingProtocol(protocol) {
    prefs.setFastingProtocol(protocol.fastingHours, protocol.eatingHours);
    set({ preferences: loadPreferences() });
    get().recompute();
  },
  setRecommendationsEnabled(enabled) {
    prefs.setActionsEnabled(enabled);
    set({ preferences: loadPreferences() });
    get().recompute();
  },
  setProtocolEnabled(enabled) {
    prefs.setProtocolOptIn(enabled);
    // Enabling Kruse pack defaults first meal to sunrise if user has never set an offset.
    if (enabled && get().preferences.firstMealOffsetMinutesAfterSunrise === 120) {
      prefs.setFirstMealOffsetMinutesAfterSunrise(0);
    }
    set({ preferences: loadPreferences() });
    get().recompute();
  },
  setFirstMealOffset(minutes) {
    prefs.setFirstMealOffsetMinutesAfterSunrise(minutes);
    set({ preferences: loadPreferences() });
    get().recompute();
  },
  setFastingStarted(value) {
    prefs.setFastingStartedAt(value);
    set({ preferences: loadPreferences() });
    get().recompute();
  },
  setWakeAlarm(enabled, soundUri) {
    prefs.setWakeAlarm(enabled, soundUri);
    set({ preferences: loadPreferences() });
  },
  setPreferredSleepHours(hours) {
    prefs.setPreferredSleepHours(hours);
    set({ preferences: loadPreferences() });
    get().recompute();
  },
  setSleepSchedule(mode, wakeOffsetMinutes, fixedBedMinuteOfDay, preferredSleepHours) {
    prefs.setSleepSchedule(mode, wakeOffsetMinutes, fixedBedMinuteOfDay, preferredSleepHours);
    set({ preferences: loadPreferences() });
    get().recompute();
  },
  applyRecommendedSleepSchedule() {
    prefs.setSleepSchedule(SleepScheduleMode.WAKE_AT_SUNRISE, 0, 22 * 60, 7.5);
    prefs.setFirstMealOffsetMinutesAfterSunrise(0);
    set({ preferences: loadPreferences() });
    get().recompute();
  },

  async searchPlaces(query) {
    if (query.trim().length === 0) return;
    set({ placeSearchLoading: true, placeSearchError: null });
    try {
      const results = await searchPlacesApi(query);
      set({ placeSearchLoading: false, placeResults: results, placeSearchError: null });
    } catch {
      set({ placeSearchLoading: false, placeResults: [], placeSearchError: 'Place search unavailable' });
    }
  },

  choosePlace(place) {
    get().updateLocation({
      latitude: place.latitude,
      longitude: place.longitude,
      timeZoneId: place.timeZoneId,
      source: LocationSource.SAVED_PLACE,
      displayName: place.displayName,
      capturedAt: Instant.now(),
    });
  },

  saveReminder(value) {
    const updated = [...get().preferences.reminders.filter((r) => r.id !== value.id), value];
    prefs.setReminders(updated);
    set({ preferences: loadPreferences() });
  },
  deleteReminder(id) {
    prefs.setReminders(get().preferences.reminders.filter((r) => r.id !== id));
    set({ preferences: loadPreferences() });
  },

  async logSignal(type, numeric = null, text = null, at = Instant.now()) {
    await addSignal(type, numeric, text, at);
    await get().reloadSignals();
    get().recompute();
  },

  completeMorningCheckIn() {
    const date = get().now.toLocalDate().toString();
    prefs.setMorningCheckInDate(date);
    set({ preferences: loadPreferences(), showMorningCheckIn: false });
  },
  skipMorningCheckIn() {
    get().completeMorningCheckIn();
  },
  dismissMorningCheckIn() {
    set({ showMorningCheckIn: false });
  },
  offerMorningCheckInIfNeeded() {
    const state = get();
    const today = state.now.toLocalDate().toString();
    if (
      state.preferencesLoaded &&
      state.preferences.lastMorningCheckInDate !== today &&
      !state.openSignalSheetRequest
    ) {
      set({ showMorningCheckIn: true });
    }
  },

  consumeLaunchRequest(openSignalSheet, openRoute) {
    set({
      openSignalSheetRequest: openSignalSheet,
      openRouteRequest: openRoute && openRoute.length > 0 ? openRoute : null,
      showMorningCheckIn: openSignalSheet ? false : get().showMorningCheckIn,
    });
  },
  clearSignalSheetRequest() {
    set({ openSignalSheetRequest: false });
  },
  clearRouteRequest() {
    set({ openRouteRequest: null });
  },

  async deletePersonalData() {
    await deleteAllSignals();
    signalsCache = [];
    prefs.clearPersonalPreferences();
    set({ preferences: loadPreferences() });
    get().recompute();
  },

  tick() {
    const before = get().now;
    get().recompute();
    const state = get();
    const fired = fireDueReminders(state, before);
    if (fired.length > 0) {
      set({ firedReminders: [...state.firedReminders, ...fired] });
    }
  },
}));

export async function initStore(): Promise<void> {
  const store = useAppStore.getState();
  allProtocolRules = await loadKruseV1();
  signalsCache = await recentSignals();
  const preferences = loadPreferences();
  useAppStore.setState({ preferences, preferencesLoaded: true });
  store.recompute(preferences.savedLocation ?? null);
}

export { PolarState };
export type { CircadianWindows };
