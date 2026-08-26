# Stateless production forecast proxy

The Android development flavor talks directly to Open-Meteo. Before a public production release, deploy this Worker against the licensed customer endpoint and set `OPEN_METEO_API_KEY` as a Worker secret. The Worker rounds coordinates, accepts no device identifier or personal signal, disables application logging, and caches provider responses for 30 minutes.

