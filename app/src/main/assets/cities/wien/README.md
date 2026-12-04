# City pack `wien`

| Source | Adapter | Layer | License |
|---|---|---|---|
| [Baumkataster](https://www.data.gv.at/katalog/dataset/c91a4635-8b7d-43fe-9b27-d95dec8392a7) (street and park trees) | `wfs-geojson` | `ogdwien:BAUMKATOGD` | CC BY 4.0, "Datenquelle: Stadt Wien – data.wien.gv.at" |
| [Kunstwerke im öffentlichen Raum](https://www.data.gv.at/katalog/dataset/3ff63cf5-8d04-4be5-9449-96411ae9fc36) (public art, memorials, plaques, fountains) | `wfs-geojson` | `ogdwien:KUNSTWERKOGD` | CC BY 4.0, "Datenquelle: Stadt Wien – data.wien.gv.at" |

Both layers come from the city's WFS at `https://data.wien.gv.at/daten/geo` (WFS 1.1.0,
`outputFormat=json`, `srsName=EPSG:4326`, bbox in longitude/latitude order). Checked on
2026-12-04.

- Trees feed the search for tree-lined stretches; single trees are never stops. Records whose
  `GATTUNG_ART` is "Jungbaum wird gepflanzt" (a young tree about to be planted) are skipped.
- Public art: `TYP` picks the category. Free-standing art and art on buildings are `art`;
  monuments, plaques, small religious monuments and graves are `historic`; `Brunnen` are
  fountains. The data set has no images.
- `area` is a convex hull of the OpenStreetMap boundary of Wien (relation 109166,
  © OpenStreetMap contributors, ODbL), widened by 200 m. It reaches a little beyond the city;
  the WFS simply returns nothing there.
- `curated.json` holds three examples in the 1st district (`"example": true`) that show the
  format. Their texts are written for Umweg.
