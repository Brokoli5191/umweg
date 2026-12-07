#!/usr/bin/env node
// Renders the map under the README screenshot with MapLibre GL JS in headless Chromium: the
// app's own basemap style, with the route, the direct walk, the stops and the markers drawn
// as the layers that core/design/.../map/OverlayLayers.kt adds on the phone. HeroScreenshot
// (app/src/test) calls it with the walk it planned; see README.md next to this file.
//
//   node render_map.js <spec.json> <map.png>

'use strict';

const fs = require('fs');
const path = require('path');
const { chromium } = require('playwright');

// The web counterpart of MapLibre Native, reading the same style specification.
const MAPLIBRE = 'https://unpkg.com/maplibre-gl@5.24.1/dist/maplibre-gl.js';

async function main() {
  const [specPath, outPath] = process.argv.slice(2);
  if (!specPath || !outPath) throw new Error('usage: node render_map.js <spec.json> <map.png>');
  const spec = JSON.parse(fs.readFileSync(specPath, 'utf8'));

  // As MapStyles.parse does: point the tile, font and sprite URLs at the configured origin.
  const raw = fs.readFileSync(spec.style, 'utf8');
  const origin = (JSON.parse(raw).metadata || {})['umweg:tilesBaseUrl'];
  const style = JSON.parse(origin && origin !== spec.tilesBaseUrl ? raw.split(origin).join(spec.tilesBaseUrl) : raw);

  const names = new Set(['marker_start', 'marker_destination', 'marker_position', ...spec.stops.map((s) => s.glyph)]);
  const glyphs = {};
  for (const name of names) {
    const svg = fs.readFileSync(path.join(spec.glyphs, `${name}.svg`));
    glyphs[name] = `data:image/svg+xml;base64,${svg.toString('base64')}`;
  }

  // WebGL without a GPU: SwiftShader.
  const browser = await chromium.launch({ args: ['--use-angle=swiftshader', '--enable-unsafe-swiftshader', '--ignore-gpu-blocklist'] });
  try {
    const page = await browser.newPage({
      viewport: { width: spec.width, height: spec.height },
      deviceScaleFactor: spec.pixelRatio,
    });
    page.on('pageerror', (e) => console.error(`page error: ${e.message}`));
    page.on('console', (m) => {
      if (m.type() === 'error' || m.type() === 'warning') console.error(`page: ${m.text()}`);
    });
    await page.setContent('<!doctype html><html><head><style>html,body,#map{margin:0;width:100%;height:100%}</style></head><body><div id="map"></div></body></html>');
    await page.addScriptTag({ url: MAPLIBRE });
    await page.evaluate(render, { spec, style, glyphs });
    await page.screenshot({ path: outPath });
  } finally {
    await browser.close();
  }
}

/** Runs in the page. Mirrors UmwegMap, MapStyles and OverlayLayers. */
async function render({ spec, style, glyphs }) {
  const ratio = window.devicePixelRatio;
  const map = new maplibregl.Map({
    container: 'map',
    style,
    attributionControl: false, // the app draws the attribution itself, as text
    interactive: false,
    fadeDuration: 0,
  });
  map.on('error', (e) => console.error(String(e.error && e.error.message)));
  await new Promise((resolve) => map.once('load', resolve));

  // applyLabelLanguage: labels in the app language where the data has them.
  for (const layer of map.getStyle().layers) {
    if (layer.type === 'symbol' && layer.source === 'openmaptiles') {
      map.setLayoutProperty(layer.id, 'text-field', ['coalesce', ['get', `name:${spec.language}`], ['get', 'name']]);
    }
  }

  // markerBitmap: the glyph at map-marker size in pen over a thin paper rim.
  const marker = async (name) => {
    const image = new Image();
    image.src = glyphs[name];
    await image.decode();
    const size = Math.round(spec.markerSize * ratio);
    const rim = spec.markerRim * ratio;
    const margin = Math.ceil(rim);
    const tinted = (color) => {
      const canvas = document.createElement('canvas');
      canvas.width = canvas.height = size;
      const g = canvas.getContext('2d');
      g.drawImage(image, 0, 0, size, size);
      g.globalCompositeOperation = 'source-in';
      g.fillStyle = color;
      g.fillRect(0, 0, size, size);
      return canvas;
    };
    const canvas = document.createElement('canvas');
    canvas.width = canvas.height = size + 2 * margin;
    const g = canvas.getContext('2d');
    // The start marker's ring, centred at (16.3, 15.9) of its 32-unit grid, is filled with paper
    // to a radius of 12.5 before the rim and the glyph, so the route that starts under it does
    // not show inside the ring (OverlayLayers.StartRingCentre, START_RING_FILL_RADIUS).
    if (name === 'marker_start') {
      const unit = size / 32;
      g.fillStyle = spec.colors.paper;
      g.beginPath();
      g.arc(margin + 16.3 * unit, margin + 15.9 * unit, 12.5 * unit, 0, 2 * Math.PI);
      g.fill();
    }
    const paper = tinted(spec.colors.paper);
    for (let i = 0; i < 8; i++) {
      const angle = (i * Math.PI) / 4;
      g.drawImage(paper, margin + rim * Math.cos(angle), margin + rim * Math.sin(angle));
    }
    g.drawImage(tinted(spec.colors.pen), margin, margin);
    return g.getImageData(0, 0, canvas.width, canvas.height);
  };
  for (const name of Object.keys(glyphs)) map.addImage(name, await marker(name), { pixelRatio: ratio });

  const none = { type: 'FeatureCollection', features: [] };
  const line = (points) => (points.length < 2 ? none : { type: 'Feature', properties: {}, geometry: { type: 'LineString', coordinates: points } });
  const point = (at, properties = {}) => (at ? { type: 'Feature', properties, geometry: { type: 'Point', coordinates: at } } : none);
  map.addSource('umweg-route', { type: 'geojson', lineMetrics: true, data: line(spec.route) });
  map.addSource('umweg-baseline', { type: 'geojson', data: line(spec.baseline) });
  map.addSource('umweg-stops', {
    type: 'geojson',
    data: { type: 'FeatureCollection', features: spec.stops.map((s) => point(s.point, { glyph: s.glyph, scale: 1, rotate: 0 })) },
  });
  map.addSource('umweg-start', { type: 'geojson', data: point(spec.start, { bearing: 0 }) });
  map.addSource('umweg-destination', { type: 'geojson', data: point(spec.destination, { bearing: 0 }) });
  map.addSource('umweg-position', { type: 'geojson', data: point(spec.position && spec.position.point, { bearing: (spec.position && spec.position.bearing) || 0 }) });

  // Under the basemap's labels; the direct walk under the route.
  const firstLabels = (map.getStyle().layers.find((l) => l.type === 'symbol') || {}).id;
  map.addLayer({
    id: 'umweg-baseline',
    type: 'line',
    source: 'umweg-baseline',
    layout: { 'line-cap': 'butt', 'line-join': 'round' },
    paint: { 'line-width': 2, 'line-color': spec.colors.penDim, 'line-dasharray': [3, 2.5] },
  }, firstLabels);
  map.addLayer({
    id: 'umweg-route',
    type: 'line',
    source: 'umweg-route',
    layout: { 'line-cap': 'round', 'line-join': 'round' },
    // revealGradient once the line is drawn in: all pen.
    paint: { 'line-width': 6, 'line-gradient': ['step', ['line-progress'], spec.colors.pen, 1.01, 'rgba(0,0,0,0)'] },
  }, firstLabels);

  const symbols = { 'icon-allow-overlap': true, 'icon-ignore-placement': true };
  map.addLayer({
    id: 'umweg-stops',
    type: 'symbol',
    source: 'umweg-stops',
    layout: { 'icon-image': ['get', 'glyph'], 'icon-size': ['get', 'scale'], 'icon-rotate': ['get', 'rotate'], ...symbols },
  });
  map.addLayer({ id: 'umweg-start', type: 'symbol', source: 'umweg-start', layout: { 'icon-image': 'marker_start', ...symbols } });
  // The flag's foot, at (11, 26.8) of its 32-unit grid, on the destination (OverlayLayers.DestinationFoot).
  const scale = spec.markerSize / 32;
  map.addLayer({
    id: 'umweg-destination',
    type: 'symbol',
    source: 'umweg-destination',
    layout: { 'icon-image': 'marker_destination', 'icon-offset': [(16 - 11) * scale, (16 - 26.8) * scale], ...symbols },
  });
  map.addLayer({
    id: 'umweg-position',
    type: 'symbol',
    source: 'umweg-position',
    layout: {
      'icon-image': 'marker_position',
      'icon-rotate': ['get', 'bearing'],
      'icon-rotation-alignment': 'map',
      'icon-pitch-alignment': 'map',
      ...symbols,
    },
  });

  // UmwegMapState.showAll: the whole route inside the content padding and the margin.
  const lons = spec.route.map((p) => p[0]);
  const lats = spec.route.map((p) => p[1]);
  map.fitBounds([[Math.min(...lons), Math.min(...lats)], [Math.max(...lons), Math.max(...lats)]], { padding: spec.padding, animate: false });
  await new Promise((resolve) => map.once('idle', resolve));
}

main().catch((e) => {
  console.error(e);
  process.exit(1);
});
