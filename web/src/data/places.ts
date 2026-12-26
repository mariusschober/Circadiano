// Port of data/PlaceSearchRepository.kt — Open-Meteo geocoding.
export interface PlaceResult {
  displayName: string;
  latitude: number;
  longitude: number;
  timeZoneId: string;
}

export async function searchPlaces(query: string): Promise<PlaceResult[]> {
  const encoded = encodeURIComponent(query.trim());
  const controller = new AbortController();
  const timer = setTimeout(() => controller.abort(), 8_000);
  try {
    const response = await fetch(
      `https://geocoding-api.open-meteo.com/v1/search?name=${encoded}&count=5&language=en&format=json`,
      { signal: controller.signal, headers: { Accept: 'application/json' } },
    );
    if (!response.ok) throw new Error(`Search provider returned ${response.status}`);
    const payload = await response.json();
    const results = payload['results'];
    if (!Array.isArray(results)) return [];
    return results.map((item: Record<string, unknown>) => {
      const name = [item['name'], item['admin1'], item['country']]
        .map((v) => (typeof v === 'string' ? v : ''))
        .filter((v, i, arr) => v.length > 0 && arr.indexOf(v) === i)
        .join(', ');
      return {
        displayName: name,
        latitude: Number(item['latitude']),
        longitude: Number(item['longitude']),
        timeZoneId: String(item['timezone']),
      };
    });
  } finally {
    clearTimeout(timer);
  }
}
