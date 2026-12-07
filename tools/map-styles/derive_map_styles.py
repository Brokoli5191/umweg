#!/usr/bin/env python3
"""Derive Umweg's map styles from the OpenFreeMap "positron" style.

Writes app/src/main/assets/styles/paper.json, night.json and grey.json (docs/SPEC.md,
section 3): recolored to the app's palettes, POI icons and shields removed, fewer labels,
every label set to ["coalesce", ["get", "name:en"], ["get", "name"]]. The app swaps
"name:en" for the app language at runtime, and replaces the tile origin recorded in
metadata["umweg:tilesBaseUrl"] with its configured one (BuildConfig.TILES_BASE_URL).

Offline helper, not part of the build. Standard library only.

    python3 tools/map-styles/derive_map_styles.py            # downloads positron
    python3 tools/map-styles/derive_map_styles.py positron.json
"""
import copy
import json
import pathlib
import sys
import urllib.request

TILES_BASE_URL = "https://tiles.openfreemap.org"
POSITRON_URL = f"{TILES_BASE_URL}/styles/positron"
OUT_DIR = pathlib.Path(__file__).resolve().parents[2] / "app/src/main/assets/styles"
ATTRIBUTION = "© OpenMapTiles © OpenStreetMap contributors"

PALETTES = {
    "paper": {
        "background": "#F3EFE2",
        "blocks": "#EFE7D3",
        "building": "#E7DECA",
        "building_outline": "#DCD2BC",
        "park": "#CFE3B8",
        "wood": "#D6E6C2",
        "ice": "#F8F6EF",
        "water": "#CFE0EA",
        "waterway": "#C2D6E3",
        "street": "#FFFFFF",
        "casing": "#DAD4C6",
        "path": "#FFFFFF",
        "rail": "#D2CCBF",
        "boundary": "#C9C1AE",
        "label": "#5F5C55",
        "label_halo": "#F3EFE2",
    },
    "night": {
        "background": "#15161B",
        "blocks": "#1B1D23",
        "building": "#1F2128",
        "building_outline": "#25282F",
        "park": "#1E3025",
        "wood": "#1C2C22",
        "ice": "#1A1B21",
        "water": "#17263A",
        "waterway": "#1B2C43",
        "street": "#2A2D36",
        "casing": "#202229",
        "path": "#2A2D36",
        "rail": "#2B2E37",
        "boundary": "#33353E",
        "label": "#8D8A80",
        "label_halo": "#15161B",
    },
    # Black ground for AMOLED screens, everything on it in neutral greys that tell the classes
    # apart by lightness alone. The areas climb in steps of about 6 L* (CIE lightness): the
    # ground, the residential blocks, wood, parks, buildings, and water as the lightest area,
    # so a river or a lake reads first. The lines are lighter than the areas they cross, with
    # these exceptions: paths and rail are close to water in grey, so they get a black casing
    # (paths on bridges) or a black base (rail), and waterways and boundaries are thin lines
    # between the areas. Streets are the lightest: nothing is lighter than #575757, which keeps
    # white (the route, the glyphs, the position marker) at 7:1 or better on every class (the
    # limit would be #595959, 7.005:1). ContrastTest checks that, and that the direct route
    # (penDim) holds 3:1 on them too.
    "grey": {
        "background": "#000000",
        "blocks": "#131313",
        "building": "#393939",
        "building_outline": "#2A2A2A",
        "park": "#2C2C2C",
        "wood": "#1F1F1F",
        "ice": "#131313",
        "water": "#474747",
        "waterway": "#3E3E3E",
        "street": "#575757",
        "casing": "#000000",
        "path": "#4E4E4E",
        # Rail is drawn as positron does, a base line with a dashed line on it: a black base
        # under light dashes, which no street or path can be taken for.
        "rail": "#000000",
        "rail_dash": "#575757",
        "boundary": "#353535",
        "label": "#B8B8B8",
        "label_halo": "#000000",
    },
}

# Positron fades some layers with opacity, which would move their colors off the palette. The
# grey look, which is read by lightness alone, draws them at the full strength of its colors.
PAINT_OVERRIDES = {
    "grey": {
        "landuse_residential": {"fill-opacity": 1},
        "landcover_wood": {"fill-opacity": 1},
        "highway_path": {"line-opacity": 1},
        "highway_minor": {"line-opacity": 1},
    },
}

# Positron draws parks, water and then the land use, with the land use faded by opacity. In grey
# the residential blocks and the wood are opaque, so they would hide parks and the small water
# inside them. Grey draws the residential blocks first, as ground, and the water after the wood,
# so the order is blocks, parks, wood, water. (layer, the layer it goes right after)
LAYER_MOVES = {
    "grey": [("landuse_residential", "background"), ("water", "landcover_wood")],
}

# Paths on bridges get a casing in these looks: in grey a path is close to water in lightness.
PATH_BRIDGE_CASING = {"grey"}
PATH_CASING_EXTRA = 2

# Layers that do not fit a quiet walking map: POI-like icons, shields, airports,
# and the labels that make the map busy.
DROP_LAYERS = {
    "aeroway-taxiway",
    "aeroway-runway-casing",
    "aeroway-area",
    "aeroway-runway",
    "highway-shield-non-us",
    "highway-shield-us-interstate",
    "road_shield_us",
    "airport",
    "highway-name-path",
    "waterway_line_label",
}

ICON_KEYS = ("icon-image", "icon-size", "icon-allow-overlap", "icon-optional", "text-offset")

LABEL_FIELD = ["coalesce", ["get", "name:en"], ["get", "name"]]


def color_for(layer_id: str, layer_type: str, p: dict) -> dict:
    """Paint overrides for one layer."""
    if layer_type == "background":
        return {"background-color": p["background"]}
    if layer_type == "symbol":
        return {"text-color": p["label"], "text-halo-color": p["label_halo"]}
    table = {
        "park": ("fill-color", "park"),
        "water": ("fill-color", "water"),
        "landcover_ice_shelf": ("fill-color", "ice"),
        "landcover_glacier": ("fill-color", "ice"),
        "landuse_residential": ("fill-color", "blocks"),
        "landcover_wood": ("fill-color", "wood"),
        "waterway": ("line-color", "waterway"),
        "road_area_pier": ("fill-color", "street"),
        "road_pier": ("line-color", "street"),
        "highway_path": ("line-color", "path"),
        "highway_minor": ("line-color", "street"),
    }
    if layer_id in table:
        prop, key = table[layer_id]
        return {prop: p[key]}
    if layer_id == "building":
        return {"fill-color": p["building"], "fill-outline-color": p["building_outline"]}
    if layer_id.startswith("boundary"):
        return {"line-color": p["boundary"]}
    if layer_id.startswith("railway"):
        return {"line-color": p.get("rail_dash", p["rail"]) if layer_id.endswith("_dashline") else p["rail"]}
    if "casing" in layer_id:
        return {"line-color": p["casing"]}
    if layer_id.startswith(("highway", "tunnel")):
        return {"line-color": p["street"]}
    if layer_type == "fill":
        return {"fill-color": p["blocks"]}
    if layer_type == "line":
        return {"line-color": p["casing"]}
    return {}


def path_bridge_casing(path: dict, p: dict) -> dict:
    """A casing under the paths on bridges, [PATH_CASING_EXTRA] px wider than the path."""
    casing = copy.deepcopy(path)
    casing["id"] = "highway_path_bridge_casing"
    casing["filter"] = ["all", path["filter"], ["==", ["get", "brunnel"], "bridge"]]
    width = casing["paint"]["line-width"]  # ["interpolate", curve, ["zoom"], z, w, z, w, ...]
    casing["paint"] = {
        "line-color": p["casing"],
        "line-width": width[:4] + [v + PATH_CASING_EXTRA if i % 2 == 0 else v for i, v in enumerate(width[4:])],
    }
    return casing


def derive(positron: dict, name: str, palette: dict) -> dict:
    style = copy.deepcopy(positron)
    style["name"] = f"Umweg {name}"
    style["metadata"] = {
        "umweg:derivedFrom": POSITRON_URL,
        "umweg:generator": "tools/map-styles/derive_map_styles.py",
        "umweg:attribution": ATTRIBUTION,
        "umweg:tilesBaseUrl": TILES_BASE_URL,
    }
    style["sources"] = {k: v for k, v in style["sources"].items() if k == "openmaptiles"}
    # No default camera: switching styles must keep the user's camera.
    for key in ("center", "zoom", "bearing", "pitch"):
        style.pop(key, None)
    layers = []
    for layer in style["layers"]:
        if layer["id"] in DROP_LAYERS:
            continue
        if layer.get("source") not in (None, "openmaptiles"):
            continue
        layout = layer.setdefault("layout", {})
        if layer["type"] == "symbol":
            for key in ICON_KEYS:
                layout.pop(key, None)
            if "text-anchor" in layout:
                layout["text-anchor"] = "center"
            layout["text-field"] = LABEL_FIELD
            paint = layer.setdefault("paint", {})
            paint.pop("text-halo-blur", None)
            paint["text-halo-width"] = 1.2
        if not layout:
            layer.pop("layout")
        layer.setdefault("paint", {}).update(color_for(layer["id"], layer["type"], palette))
        layer["paint"].update(PAINT_OVERRIDES.get(name, {}).get(layer["id"], {}))
        layers.append(layer)
    for moved, after in LAYER_MOVES.get(name, []):
        layer = next(l for l in layers if l["id"] == moved)
        layers.remove(layer)
        layers.insert(next(i for i, l in enumerate(layers) if l["id"] == after) + 1, layer)
    if name in PATH_BRIDGE_CASING:
        at = next(i for i, l in enumerate(layers) if l["id"] == "highway_path")
        layers.insert(at, path_bridge_casing(layers[at], palette))
    style["layers"] = layers
    uses_sprite = any(
        key in layer.get("layout", {}) or key in layer.get("paint", {})
        for layer in layers
        for key in ("icon-image", "fill-pattern", "line-pattern", "background-pattern")
    )
    if not uses_sprite:
        style.pop("sprite", None)
    return style


def main() -> None:
    if len(sys.argv) > 1:
        positron = json.loads(pathlib.Path(sys.argv[1]).read_text(encoding="utf-8"))
    else:
        request = urllib.request.Request(POSITRON_URL, headers={"User-Agent": "Umweg-style-tool"})
        with urllib.request.urlopen(request, timeout=30) as response:
            positron = json.load(response)
    OUT_DIR.mkdir(parents=True, exist_ok=True)
    for name, palette in PALETTES.items():
        out = OUT_DIR / f"{name}.json"
        out.write_text(json.dumps(derive(positron, name, palette), indent=1, ensure_ascii=False) + "\n", encoding="utf-8")
        print(f"wrote {out}")


if __name__ == "__main__":
    main()
