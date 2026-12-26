// Port of screens/LocationScreen.kt.
import { useState } from 'react';
import { MapPin, Search } from 'lucide-react';
import { useAppStore } from '../app/store';
import { ScreenHeader } from '../components/common';

export function LocationScreen({ onBack }: { onBack: () => void }) {
  const state = useAppStore();
  const [query, setQuery] = useState('');
  return (
    <div className="screen">
      <ScreenHeader title="Location" subtitle="Approximate access is enough" onBack={onBack} />
      <div className="screen-body">
        <div className="card card-18">
          <div className="t-label-sm dim">CURRENT SOLAR ANCHOR</div>
          <div className="t-title-lg" style={{ marginTop: 5 }}>
            {state.location.displayName}
          </div>
          <div className="t-body-sm dim">
            {state.location.latitude.toFixed(2)}, {state.location.longitude.toFixed(2)} •{' '}
            {state.location.timeZoneId}
          </div>
          <button className="btn btn-block" style={{ marginTop: 12 }} onClick={() => void state.requestDeviceLocation()}>
            <MapPin size={16} />
            Use approximate device location
          </button>
        </div>

        <div className="t-title-md">Or search for a place</div>
        <input
          className="input"
          value={query}
          placeholder="City or region"
          onChange={(e) => setQuery(e.target.value)}
          onKeyDown={(e) => {
            if (e.key === 'Enter') void state.searchPlaces(query);
          }}
        />
        <button
          className="btn btn-block"
          disabled={query.trim().length === 0 || state.placeSearchLoading}
          onClick={() => void state.searchPlaces(query)}
        >
          {state.placeSearchLoading ? <span className="spinner" /> : <Search size={16} />}
          Search
        </button>
        {state.placeSearchError ? <div className="t-body-sm acc-error">{state.placeSearchError}</div> : null}
        {state.placeResults.map((place, i) => (
          <div
            key={i}
            className="card card-clickable"
            onClick={() => {
              state.choosePlace(place);
              onBack();
            }}
          >
            <div className="row">
              <MapPin size={18} className="acc-primary" />
              <div style={{ paddingLeft: 10 }}>
                <div className="t-title-md">{place.displayName}</div>
                <div className="t-body-sm dim">{place.timeZoneId}</div>
              </div>
            </div>
          </div>
        ))}
        <div className="t-body-sm dim">
          Without permission or network, Circadiano keeps using the estimated region and still calculates
          the complete solar day offline.
        </div>
      </div>
    </div>
  );
}
