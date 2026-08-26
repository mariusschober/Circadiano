const WEATHER_HOST = "https://customer-api.open-meteo.com";
const MARINE_HOST = "https://marine-api.open-meteo.com";

export default {
  async fetch(request, env) {
    const incoming = new URL(request.url);
    if (request.method !== "GET") return new Response("Method not allowed", { status: 405 });
    if (incoming.pathname !== "/v1/forecast" && incoming.pathname !== "/v1/marine") {
      return new Response("Not found", { status: 404 });
    }

    const latitude = Number(incoming.searchParams.get("latitude"));
    const longitude = Number(incoming.searchParams.get("longitude"));
    if (!Number.isFinite(latitude) || !Number.isFinite(longitude)) {
      return new Response("Invalid coordinates", { status: 400 });
    }

    incoming.searchParams.set("latitude", (Math.round(latitude * 50) / 50).toFixed(2));
    incoming.searchParams.set("longitude", (Math.round(longitude * 50) / 50).toFixed(2));
    if (incoming.pathname === "/v1/forecast") incoming.searchParams.set("apikey", env.OPEN_METEO_API_KEY);

    const upstream = new URL(incoming.pathname, incoming.pathname === "/v1/forecast" ? WEATHER_HOST : MARINE_HOST);
    upstream.search = incoming.search;
    const response = await fetch(upstream, {
      headers: { Accept: "application/json" },
      cf: { cacheTtl: 1800, cacheEverything: true },
    });
    return new Response(response.body, {
      status: response.status,
      headers: {
        "Content-Type": "application/json",
        "Cache-Control": "public, max-age=1800",
      },
    });
  },
};

