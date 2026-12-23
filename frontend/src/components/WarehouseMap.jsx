import { useEffect, useRef } from 'react';
import L from 'leaflet';
import 'leaflet/dist/leaflet.css';
import { formatCurrency, formatDistance } from '../utils/formatters';

export default function WarehouseMap({ warehouses = [], onSelectWarehouse, height = '360px' }) {
  const containerRef = useRef(null);
  const mapRef = useRef(null);
  const layerGroupRef = useRef(null);

  useEffect(() => {
    if (!containerRef.current || mapRef.current) return;
    const map = L.map(containerRef.current, {
      center: [17.5, 75.5],
      zoom: 5,
      scrollWheelZoom: false,
    });
    L.tileLayer('https://tile.openstreetmap.org/{z}/{x}/{y}.png', {
      attribution: '&copy; OpenStreetMap contributors',
      maxZoom: 19,
    }).addTo(map);

    mapRef.current = map;
    layerGroupRef.current = L.layerGroup().addTo(map);

    return () => {
      map.remove();
      mapRef.current = null;
      layerGroupRef.current = null;
    };
  }, []);

  useEffect(() => {
    const map = mapRef.current;
    const group = layerGroupRef.current;
    if (!map || !group) return;

    group.clearLayers();
    const coords = [];

    const validWarehouses = warehouses.filter((w) => {
      const lat = Number(w.latitude);
      const lng = Number(w.longitude);
      return w.latitude && w.longitude && !Number.isNaN(lat) && !Number.isNaN(lng);
    });

    validWarehouses.forEach((w) => {
      coords.push([Number(w.latitude), Number(w.longitude)]);
    });

    // Draw connecting route line underneath markers so it never intercepts marker clicks
    if (coords.length > 1) {
      L.polyline(coords, {
        color: '#2F6F6B',
        weight: 1.75,
        dashArray: '5, 6',
        opacity: 0.6,
        interactive: false,
      }).addTo(group);
      map.fitBounds(L.latLngBounds(coords).pad(0.28));
    } else if (coords.length === 1) {
      map.setView(coords[0], 10);
    }

    validWarehouses.forEach((w) => {
      const lat = Number(w.latitude);
      const lng = Number(w.longitude);
      const color = w.status === 'ACTIVE' ? '#2C5270' : w.status === 'MAINTENANCE' ? '#9A6B2F' : '#7B8794';

      const marker = L.circleMarker([lat, lng], {
        radius: 10,
        fillColor: color,
        color: '#FFFFFF',
        weight: 2.5,
        opacity: 1,
        fillOpacity: 0.92,
      });

      marker.bindPopup(`
        <div style="font-family: 'Times New Roman', serif; min-width: 170px;">
          <strong style="color:#1F2933; font-size:14px;">${w.name}</strong><br/>
          <span style="color:#2C5270; font-size:12px; font-weight:bold;">${w.code}</span> ·
          <span style="color:#52606D; font-size:12px;">${w.city}</span>
          <div style="margin-top:6px; font-size:12px; color:#52606D;">
            Distance: ${formatDistance(w.distanceKm)}<br/>
            Handling: ${formatCurrency(w.fulfilmentCost)}<br/>
            Status: ${w.status || (w.active ? 'ACTIVE' : 'INACTIVE')}
          </div>
        </div>
      `);

      marker.on('click', () => {
        if (onSelectWarehouse) onSelectWarehouse(w);
      });

      marker.addTo(group);
      marker.bringToFront();
    });
  }, [warehouses, onSelectWarehouse]);

  return (
    <div
      ref={containerRef}
      style={{ height }}
      className="w-full rounded-lg border border-sand overflow-hidden z-0 bg-cream"
      aria-label="Fulfilment hub geographical map"
    />
  );
}
