"""Reproduce author-model experiments; this is not the Android recommendation engine.

Uses the already installed NumPy, without pip/Numba/SciPy. Source files and MIT
notices are cached in ignored tmp/thermal-reference and pinned by SHA-256.
Default: offline run and comparison with saved fixtures. --fetch explicitly
downloads the small pinned sources; --write explicitly updates research results.
Only scalar mathematical kernels are loaded from pythermalcomfort, without
changing their equations. JOS-3 runs as the unmodified author package.
"""
from __future__ import annotations

import argparse
import ast
import hashlib
import json
import math
import sys
import time
import types
import urllib.request
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
MANIFEST_PATH = Path(__file__).with_name("reference-sources.json")
FIXTURES = ROOT / "docs/research/fixtures/thermal-reference-results.json"
CACHE = ROOT / "tmp/thermal-reference"


def get_sources(fetch: bool) -> dict:
    manifest = json.loads(MANIFEST_PATH.read_text(encoding="utf-8"))
    for item in manifest["files"]:
        target = CACHE / item["path"]
        if not target.exists() and fetch:
            target.parent.mkdir(parents=True, exist_ok=True)
            with urllib.request.urlopen(item["url"], timeout=30) as response:
                data = response.read(1_000_000)
            if hashlib.sha256(data).hexdigest() != item["sha256"]:
                raise ValueError(f"Unexpected source bytes: {item['path']}")
            target.write_bytes(data)
        if not target.exists():
            raise FileNotFoundError(f"Missing {target}; use --fetch once to cache pinned sources")
        if hashlib.sha256(target.read_bytes()).hexdigest() != item["sha256"]:
            raise ValueError(f"Source hash mismatch: {target}")
    return manifest


def scalar_kernel(filename: str, functions: set[str], assignments: set[str], namespace: dict) -> dict:
    """Keep exact author function bodies; remove only JIT decorators/import wrappers."""
    tree = ast.parse((CACHE / filename).read_text(encoding="utf-8-sig"))
    body = []
    found = set()
    for node in tree.body:
        if isinstance(node, ast.FunctionDef) and node.name in functions:
            node.decorator_list = []
            body.append(node)
            found.add(node.name)
        elif isinstance(node, ast.Assign):
            names = {n.id for n in node.targets if isinstance(n, ast.Name)}
            if names & assignments:
                body.append(node)
                found |= names
    if not functions <= found or not assignments <= found:
        raise ValueError(f"Missing pinned kernel declarations in {filename}")
    selected = ast.fix_missing_locations(ast.Module(body=body, type_ignores=[]))
    exec(compile(selected, str(CACHE / filename), "exec"), namespace)
    return namespace


def check(name: str, condition: bool, checks: list[dict]) -> None:
    if not condition:
        raise AssertionError(name)
    checks.append({"id": name, "passed": True})


def gagge_experiments(np, checks: list[dict]) -> list[dict]:
    namespace = scalar_kernel("two_nodes_gagge.py", {"_gagge_two_nodes_optimized"}, set(), {
        "math": math, "met_to_w_m2": 58.15,
        "Postures": types.SimpleNamespace(sitting=types.SimpleNamespace(value="sitting")),
    })
    kernel = namespace["_gagge_two_nodes_optimized"]
    cases = [
        ("set_documented_example", 25, 25, .1, 50, 1.2, .5),
        ("warm_light", 28, 28, .5, 50, 2.0, .35),
        ("warm_heavier", 28, 28, .5, 50, 2.0, 1.0),
        ("warm_humid", 28, 28, .5, 90, 2.0, .35),
        ("warm_airflow", 28, 28, 1.5, 50, 2.0, .35),
        ("warm_radiant", 28, 38, .5, 50, 2.0, .35),
        ("warm_high_activity", 28, 28, .5, 50, 3.5, .35),
        ("near_wettedness_cap_a", 35, 35, 1.5, 90, 2.5, .2),
        ("near_wettedness_cap_b", 35.001, 35.001, 1.5, 90, 2.5, .2),
    ]
    results = []
    for name, air, radiant, wind, rh, met, clo in cases:
        vapor_torr = rh / 100 * math.exp(18.6686 - 4030.183 / (air + 235))
        out = kernel(air, radiant, wind, met, clo, vapor_torr, 0, 1.8258, 101325, "standing")
        check(name + "_finite", bool(np.isfinite(out).all()), checks)
        results.append({"id": name, "input": {"air_c": air, "radiant_c": radiant,
            "body_airflow_ms": wind, "rh_percent": rh, "met": met, "clo": clo},
            "output": {"set_c": out[0], "core_c": out[7], "skin_c": out[8],
                "wettedness": out[11], "max_wettedness": out[12], "discomfort": out[16]},
            "note": "Fixed reference simulation; not an outing-duration model or an individual prediction."})
    by_id = {row["id"]: row["output"] for row in results}
    baseline = by_id["warm_light"]["set_c"]
    check("set_matches_documented_24_3", abs(by_id["set_documented_example"]["set_c"] - 24.3) < .05, checks)
    for key in ("warm_heavier", "warm_humid", "warm_radiant", "warm_high_activity"):
        check(key + "_raises_set_in_this_case", by_id[key]["set_c"] > baseline, checks)
    check("airflow_lowers_set_in_this_case", by_id["warm_airflow"]["set_c"] < baseline, checks)
    check("corrected_wettedness_cap_continuity", abs(by_id["near_wettedness_cap_a"]["set_c"] -
        by_id["near_wettedness_cap_b"]["set_c"]) < .02, checks)
    return results


def solar_experiments(np, checks: list[dict]) -> dict:
    names = {"_find_span", "_projected_area_factor", "_solar_gain_scalar"}
    assignments = {"_POSTURE_STANDING", "_POSTURE_SITTING", "_POSTURE_SUPINE", "_ALT_RANGE",
                   "_AZ_RANGE", "_FP_TABLE_STANDING", "_FP_TABLE_SITTING"}
    ns = scalar_kernel("solar_gain.py", names, assignments, {"math": math, "np": np})
    # No supine cases: the rotation helper is intentionally not loaded.
    kernel = ns["_solar_gain_scalar"]
    erf, delta = kernel(0, 120, 800, .5, .5, .5, .7, .6, 1)
    check("solar_documented_erf_43_3", abs(erf - 43.3) < .05, checks)
    check("solar_documented_delta_mrt_10_4", abs(delta - 10.4) < .05, checks)
    check("solar_invalid_altitude_returns_unknown", bool(np.isnan(kernel(-1, 120, 800, 1, 1, 1, .7, .2, 0)[0])), checks)

    # Component-based diagnostic extension, not the validated indoor SolarCal routine.
    # Supplied GHI/DHI/DNI must already be consistent. No invented DHI=0.2*DNI.
    def absorbed(dni, dhi, ghi, direct_fraction=1, sky_view=1, albedo=.2, absorptivity=.7):
        fp = ns["_projected_area_factor"](45, 90, 0)
        return absorptivity * .725 * (fp * direct_fraction * dni + .5 * sky_view * dhi +
                                     .5 * sky_view * albedo * ghi)

    dni, dhi = 700, 100
    ghi = dni * math.sin(math.radians(45)) + dhi
    open_sun = absorbed(dni, dhi, ghi)
    direct_shade = absorbed(dni, dhi, ghi, direct_fraction=0)
    cloud = absorbed(0, 100, 100)
    snow = absorbed(dni, dhi, ghi, albedo=.8)
    night = absorbed(0, 0, 0)
    check("component_shade_reduces_absorbed_shortwave", 0 < direct_shade < open_sun, checks)
    check("component_clouds_can_leave_diffuse_shortwave", cloud > 0, checks)
    check("component_snow_reflection_increases_shortwave", snow > open_sun, checks)
    check("component_night_has_no_shortwave", night == 0, checks)
    return {"author_example": {"erf_wm2": erf, "delta_mrt_c": delta},
        "component_diagnostic": {"input": {"altitude_degrees": 45, "sharp_degrees": 90,
            "dni_wm2": dni, "dhi_wm2": dhi, "ghi_wm2": ghi},
            "absorbed_shortwave_wm2": {"sun": open_sun, "direct_shade_same_sky_and_ground": direct_shade,
                "diffuse_only": cloud, "snow_reflection": snow, "night": night},
            "note": "Developer diagnostic using measured/predicted components. Not outdoor validation, not a temperature correction."}}


def jos3_experiments(np, checks: list[dict]) -> dict:
    sys.path.insert(0, str(CACHE))
    import jos3

    # These are the author's reference defaults, NOT the user's characteristics.
    reference_person = {"height": 1.72, "weight": 74.43, "age": 20, "sex": "male", "fat": 15}

    def run(name: str, phases: list[dict], step_seconds=60) -> dict:
        model = jos3.JOS3(**reference_person)
        initial = {"skin_c": float(model.TskMean), "head_core_c": float(model.Tcr[0]),
                   "central_blood_c": float(model.Tcb), "basal_wm2": float(model.BMR)}
        snapshots = []
        water_loss = 0.0
        elapsed = 0
        for phase in phases:
            model.Ta = phase["air_c"]
            model.Tr = phase.get("radiant_c", phase["air_c"])
            model.RH = phase["rh_percent"]
            model.Va = phase["body_airflow_ms"]
            model.Icl = phase["clo"]
            # PAR is not MET: it is a ratio to this reference body's basal rate.
            model.PAR = phase["metabolic_wm2"] / model.BMR
            for _ in range(phase["minutes"] * 60 // step_seconds):
                model.simulate(1, dtime=step_seconds)
                last = model._history[-1]
                water_loss += last["Wle"] * step_seconds
            elapsed += phase["minutes"]
            last = model._history[-1]
            # Use the correctly calculated timestep output. Upstream 0.5.0 Wet/WetMean
            # property getters pass evaporation() arguments in a different order.
            snapshot = {"elapsed_minutes": elapsed, "skin_c": float(model.TskMean),
                "head_core_c": float(model.Tcr[0]), "central_blood_c": float(model.Tcb),
                "skin_wettedness_previous_step": float(last["WetMean"]),
                "actual_heat_production_wm2": float(last["Met"] / model.BSA.sum()),
                "modeled_evaporative_mass_loss_g": float(water_loss)}
            check(name + f"_{elapsed}_finite", all(math.isfinite(v) for v in snapshot.values()), checks)
            snapshots.append(snapshot)
        return {"id": name, "step_seconds": step_seconds, "phases": phases, "initial": initial,
                "snapshots": snapshots, "final_state": model.bodytemp.tolist()}

    def phase(air=15, rh=50, wind=1, metabolic=115, clo=.8, minutes=60, radiant=None):
        return {"air_c": air, "radiant_c": air if radiant is None else radiant,
                "rh_percent": rh, "body_airflow_ms": wind, "metabolic_wm2": metabolic,
                "clo": clo, "minutes": minutes}

    scenarios = [
        ("boundary_9_9", [phase(air=9.9)]),
        ("boundary_10_1", [phase(air=10.1)]),
        ("steady_60", [phase()]),
        ("split_30_30", [phase(minutes=30), phase(minutes=30)]),
        ("steady_120", [phase(minutes=120)]),
        ("steady_240", [phase(minutes=240)]),
        ("walk_then_rest", [phase(minutes=45), phase(metabolic=70, minutes=15)]),
        ("rest_then_walk", [phase(metabolic=70, minutes=15), phase(minutes=45)]),
        ("fresh_rest_15", [phase(metabolic=70, minutes=15)]),
        ("warm_light", [phase(air=30, rh=40, wind=.5, metabolic=115, clo=.35)]),
        ("warm_heavy", [phase(air=30, rh=40, wind=.5, metabolic=115, clo=1.0)]),
        ("warm_humid", [phase(air=30, rh=90, wind=.5, metabolic=115, clo=.35)]),
        ("warm_radiant", [phase(air=30, radiant=40, rh=40, wind=.5, metabolic=115, clo=.35)]),
        ("cold_light", [phase(air=0, wind=3, metabolic=70, clo=.5)]),
        ("cold_heavy", [phase(air=0, wind=3, metabolic=70, clo=2.0)]),
    ]
    cases = [run(name, phases) for name, phases in scenarios]
    finer = run("steady_60_step_30s", [phase()], step_seconds=30)
    cases.append(finer)
    by_id = {case["id"]: case for case in cases}
    final = lambda name: by_id[name]["snapshots"][-1]
    split_error = max(abs(a - b) for a, b in zip(by_id["steady_60"]["final_state"], by_id["split_30_30"]["final_state"]))
    step_error = max(abs(a - b) for a, b in zip(by_id["steady_60"]["final_state"], finer["final_state"]))
    boundary_skin_difference = abs(final("boundary_9_9")["skin_c"] - final("boundary_10_1")["skin_c"])
    order_difference = abs(final("walk_then_rest")["skin_c"] - final("rest_then_walk")["skin_c"])
    restart_difference = abs(final("walk_then_rest")["skin_c"] - final("fresh_rest_15")["skin_c"])
    check("jos3_split_preserves_all_83_temperatures", split_error < 1e-10, checks)
    check("jos3_step_convergence_in_mild_case", step_error < .15, checks)
    check("jos3_no_switch_at_10_in_this_case", boundary_skin_difference < .2, checks)
    check("jos3_phase_order_matters", order_difference > .001, checks)
    check("jos3_resetting_at_stop_loses_history", restart_difference > .001, checks)
    check("jos3_cold_insulation_preserves_warmer_skin", final("cold_heavy")["skin_c"] > final("cold_light")["skin_c"], checks)
    # Reproduce the author-property discrepancy without modifying upstream equations.
    audit = jos3.JOS3(**reference_person)
    audit.Ta = audit.Tr = 25; audit.RH = 50; audit.Va = .2; audit.Icl = .5; audit.PAR = 115 / audit.BMR
    audit.simulate(60)
    internal_wet = float(audit._history[-1]["WetMean"])
    getter_wet = float(audit.WetMean)
    check("jos3_0_5_0_wet_getter_discrepancy_reproduced", abs(internal_wet - getter_wet) > .1, checks)
    return {"reference_person": reference_person, "body_surface_m2": float(audit.BSA.sum()),
        "note": "Author simulation, not measured human data; uniform clo for diagnostics, not a real garment ensemble. Body fat is fixed only inside this research reference, never estimated from the user.",
        "diagnostics": {"split_max_node_difference_c": split_error, "step_60_vs_30s_max_difference_c": step_error,
            "boundary_skin_difference_c": boundary_skin_difference, "phase_order_skin_difference_c": order_difference,
            "stop_reset_skin_difference_c": restart_difference,
            "upstream_wet_getter_audit": {"correct_timestep_wettedness": internal_wet,
                                         "getter_wettedness": getter_wet}}, "cases": cases}


def compare(expected, actual, path="root"):
    if isinstance(expected, dict):
        if expected.keys() != actual.keys():
            raise AssertionError(f"Changed keys at {path}")
        for key in expected:
            compare(expected[key], actual[key], path + "." + key)
    elif isinstance(expected, list):
        if len(expected) != len(actual):
            raise AssertionError(f"Changed length at {path}")
        for index, (e, a) in enumerate(zip(expected, actual)):
            compare(e, a, path + f"[{index}]")
    elif isinstance(expected, (int, float)) and not isinstance(expected, bool):
        if not math.isclose(expected, actual, rel_tol=1e-8, abs_tol=1e-7):
            raise AssertionError(f"Changed reference value at {path}: {expected} != {actual}")
    elif expected != actual:
        raise AssertionError(f"Changed value at {path}: {expected!r} != {actual!r}")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--fetch", action="store_true")
    parser.add_argument("--write", action="store_true")
    args = parser.parse_args()
    manifest = get_sources(args.fetch)
    try:
        import numpy as np
    except ImportError as error:
        raise SystemExit("Use an existing Python with NumPy; this script does not install packages.") from error
    started = time.perf_counter()
    checks = []
    results = {"purpose": "Research reference experiments only; not validation of Android clothing recommendations.",
        "sources": {key: manifest[key] for key in ("jos3", "pythermalcomfort")},
        "gagge": gagge_experiments(np, checks), "solar": solar_experiments(np, checks),
        "jos3": jos3_experiments(np, checks), "checks": checks}
    if args.write:
        FIXTURES.parent.mkdir(parents=True, exist_ok=True)
        FIXTURES.write_text(json.dumps(results, ensure_ascii=False, indent=2, allow_nan=False) + "\n", encoding="utf-8")
    else:
        compare(json.loads(FIXTURES.read_text(encoding="utf-8")), results)
    print(json.dumps({"checks_passed": len(checks), "gagge_cases": len(results["gagge"]),
        "jos3_cases": len(results["jos3"]["cases"]), "seconds": round(time.perf_counter() - started, 3),
        "fixtures": str(FIXTURES), "mode": "write" if args.write else "offline comparison"}, ensure_ascii=False))


if __name__ == "__main__":
    main()
