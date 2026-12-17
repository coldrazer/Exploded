#!/usr/bin/env python3
"""Generate shared SceneSpec fixtures used by both the Kotlin domain tests and the proxy tests.

Writes schema/fixtures/<name>.json plus schema/fixtures/manifest.json, which records the expected
outcome for each file: "ok", "malformed" (wrong shape, NaN, bad JSON) or "invalid" (right shape,
broken semantic rule, with the issue path that must be reported).

Run from the repo root:  python3 scripts/gen_fixtures.py
"""
import copy
import json
import os
import sys

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
OUT = os.path.join(ROOT, "schema", "fixtures")


def base_spec():
    return {
        "schemaVersion": 1,
        "id": "test_flashlight",
        "title": "Flashlight",
        "prompt": "How does a flashlight work?",
        "summary": "Batteries push current through a switch to an LED; a reflector shapes the light into a beam.",
        "parts": [
            {
                "id": "body", "name": "Body tube", "primitive": "cylinder",
                "params": {"radius": 0.02, "height": 0.14}, "position": [0, 0, 0], "rotationDeg": [0, 0, 90],
                "colorToken": "darkMetal", "explodeAxis": [0, -1, 0], "explodeDistance": 0.0,
                "function": "Holds the batteries and carries current along its wall.",
                "failureEffect": "Without the tube there is no return path, so the circuit stays open.",
            },
            {
                "id": "battery_a", "name": "Battery A", "primitive": "cylinder",
                "params": {"radius": 0.009, "height": 0.05}, "position": [-0.03, 0, 0], "rotationDeg": [0, 0, 90],
                "colorToken": "copper", "explodeAxis": [0, 1, 0], "explodeDistance": 0.1,
                "function": "Stores chemical energy and supplies 1.5 volts.",
                "failureEffect": "A flat cell drops the voltage and the LED dims or goes out.",
            },
            {
                "id": "battery_b", "name": "Battery B", "primitive": "cylinder",
                "params": {"radius": 0.009, "height": 0.05}, "position": [0.025, 0, 0], "rotationDeg": [0, 0, 90],
                "colorToken": "copper", "explodeAxis": [0, 1, 0], "explodeDistance": 0.16,
                "function": "Adds a second 1.5 volts in series.",
                "failureEffect": "With one cell missing the LED gets too little voltage to light.",
            },
            {
                "id": "reflector", "name": "Reflector", "primitive": "cone",
                "params": {"radius": 0.03, "height": 0.03}, "position": [0.085, 0, 0], "rotationDeg": [0, 0, 90],
                "colorToken": "metal", "explodeAxis": [1, 0, 0], "explodeDistance": 0.1,
                "function": "Bounces stray light forward into a beam.",
                "failureEffect": "Light spills sideways and the beam loses reach.",
            },
            {
                "id": "led", "name": "LED", "primitive": "sphere",
                "params": {"radius": 0.006}, "position": [0.08, 0, 0], "parentId": "reflector",
                "colorToken": "accent", "explodeAxis": [0, 0, 1], "explodeDistance": 0.05,
                "function": "Turns current into light.",
                "failureEffect": "No light at all.",
            },
        ],
        "steps": [
            {"partIds": ["battery_a", "battery_b"], "caption": "Drop both cells into the tube, positive end forward."},
            {"partIds": ["reflector", "led"], "caption": "Seat the LED in the reflector and screw on the head."},
        ],
        "quiz": [
            {"question": "Why are the two batteries placed in series?", "options": ["To add their voltages", "To last twice as long", "To keep the tube balanced", "To cool the LED"], "answerIndex": 0, "explanation": "Series cells add voltage: two 1.5 V cells give about 3 V."},
            {"question": "What does the reflector do?", "options": ["Stores charge", "Shapes light into a beam", "Switches the circuit", "Holds the batteries"], "answerIndex": 1, "explanation": "Its curved surface redirects stray light forward."},
            {"question": "What completes the circuit back to the battery?", "options": ["The lens", "The reflector", "The metal body tube", "The LED"], "answerIndex": 2, "explanation": "The metal tube carries the return current."},
        ],
    }


def write(name, data, expect, path=None, raw=None):
    file = f"{name}.json"
    with open(os.path.join(OUT, file), "w") as fh:
        if raw is not None:
            fh.write(raw)
        else:
            json.dump(data, fh, indent=2)
            fh.write("\n")
    entry = {"file": file, "expect": expect}
    if path:
        entry["path"] = path
    return entry


def mutate(fn):
    spec = base_spec()
    fn(spec)
    return spec


def main():
    os.makedirs(OUT, exist_ok=True)
    for f in os.listdir(OUT):
        if f.endswith(".json"):
            os.remove(os.path.join(OUT, f))
    m = []

    # ---- valid ----
    m.append(write("valid_base", base_spec(), "ok"))
    m.append(write("valid_no_rotation", mutate(lambda s: [p.pop("rotationDeg", None) for p in s["parts"]]), "ok"))
    m.append(write("valid_null_parent", mutate(lambda s: s["parts"][0].__setitem__("parentId", None)), "ok"))

    def all_primitives(s):
        extra = [
            ("box_part", "box", {"size": [0.02, 0.03, 0.04], "cornerRadius": 0.002}),
            ("torus_part", "torus", {"outerRadius": 0.03, "innerRadius": 0.02}),
            ("capsule_part", "capsule", {"radius": 0.01, "height": 0.05}),
            ("gear_part", "gear", {"radius": 0.03, "thickness": 0.01, "teeth": 12, "toothDepth": 0.005}),
        ]
        for i, (pid, prim, params) in enumerate(extra):
            s["parts"].append({
                "id": pid, "name": pid.replace("_", " ").title(), "primitive": prim, "params": params,
                "position": [0, 0.05 * (i + 1), 0], "colorToken": "plastic",
                "explodeAxis": [0, 0, 1], "explodeDistance": 0.2,
                "function": "Fixture part.", "failureEffect": "Fixture failure.",
            })
        s["steps"].append({"partIds": [e[0] for e in extra], "caption": "Add the extra parts."})
    m.append(write("valid_all_primitives", mutate(all_primitives), "ok"))

    def max_sizes(s):
        for i in range(40 - len(s["parts"])):
            s["parts"].append({
                "id": f"filler_{i}", "name": f"Filler {i}", "primitive": "box", "params": {"size": [0.01, 0.01, 0.01]},
                "position": [-1, 1, -1], "colorToken": "metal", "explodeAxis": [1, 0, 0], "explodeDistance": 1.0,
                "function": "f" * 280, "failureEffect": "x" * 280,
            })
        while len(s["steps"]) < 12:
            s["steps"].append({"partIds": [f"filler_{len(s['steps'])}"], "caption": "c" * 160})
    m.append(write("valid_at_limits", mutate(max_sizes), "ok"))

    def base_parts_unstepped(s):
        s["steps"] = [{"partIds": ["battery_a"], "caption": "One"}, {"partIds": ["led"], "caption": "Two"}]
    m.append(write("valid_unstepped_base_parts", mutate(base_parts_unstepped), "ok"))

    # ---- malformed: shape errors caught by the parser ----
    m.append(write("bad_not_json", None, "malformed", raw="{ this is not json"))
    m.append(write("bad_empty_object", {}, "malformed"))
    m.append(write("bad_array_root", None, "malformed", raw="[1,2,3]"))
    m.append(write("bad_nan_position", None, "malformed",
                   raw=json.dumps(base_spec()).replace('"position": [-0.03, 0, 0]', '"position": [NaN, 0, 0]')))
    m.append(write("bad_infinity_radius", None, "malformed",
                   raw=json.dumps(base_spec()).replace('"radius": 0.006', '"radius": Infinity')))
    m.append(write("bad_missing_parts", mutate(lambda s: s.pop("parts")), "malformed"))
    m.append(write("bad_missing_quiz", mutate(lambda s: s.pop("quiz")), "malformed"))
    m.append(write("bad_missing_part_name", mutate(lambda s: s["parts"][1].pop("name")), "malformed"))
    m.append(write("bad_unknown_primitive", mutate(lambda s: s["parts"][1].__setitem__("primitive", "tube")), "malformed"))
    m.append(write("bad_unknown_color", mutate(lambda s: s["parts"][1].__setitem__("colorToken", "neonPink")), "malformed"))
    m.append(write("bad_unknown_field", mutate(lambda s: s.__setitem__("hack", "<script>")), "malformed"))
    m.append(write("bad_position_string", mutate(lambda s: s["parts"][1].__setitem__("position", "0,0,0")), "malformed"))
    m.append(write("bad_teeth_float", mutate(lambda s: s["parts"][0].__setitem__("params", {"radius": 0.03, "thickness": 0.01, "teeth": 12.5, "toothDepth": 0.005})), "malformed"))
    m.append(write("bad_title_number", mutate(lambda s: s.__setitem__("title", 42)), "malformed"))

    # ---- invalid: semantic errors with the path that must be reported ----
    def inv(name, fn, path):
        m.append(write(name, mutate(fn), "invalid", path))

    inv("inv_schema_version", lambda s: s.__setitem__("schemaVersion", 2), "schemaVersion")
    inv("inv_id_hyphen", lambda s: s.__setitem__("id", "bad-id"), "id")
    inv("inv_part_id_upper", lambda s: s["parts"][1].__setitem__("id", "Battery"), "parts[1].id")
    inv("inv_duplicate_part_id", lambda s: s["parts"][2].__setitem__("id", "battery_a"), "parts[2].id")
    inv("inv_too_few_parts", lambda s: s.__setitem__("parts", s["parts"][:3]), "parts")
    inv("inv_too_many_parts", lambda s: s["parts"].extend([dict(s["parts"][1], id=f"x{i}") for i in range(40)]), "parts")
    inv("inv_one_step", lambda s: s.__setitem__("steps", s["steps"][:1]), "steps")
    inv("inv_thirteen_steps", lambda s: s.__setitem__("steps", [{"partIds": ["battery_a"] if i == 0 else ["led"] if i == 1 else ["body"] if i == 2 else ["reflector"] if i == 3 else ["battery_b"] if i == 4 else ["body"], "caption": "c"} for i in range(13)]), "steps")
    inv("inv_step_unknown_part", lambda s: s["steps"][0]["partIds"].append("ghost"), "steps[0].partIds[2]")
    inv("inv_step_duplicate_part", lambda s: s["steps"][1]["partIds"].append("battery_a"), "steps[1].partIds[2]")
    inv("inv_step_empty", lambda s: s["steps"][0].__setitem__("partIds", []), "steps[0].partIds")
    inv("inv_parent_unknown", lambda s: s["parts"][4].__setitem__("parentId", "nobody"), "parts[4].parentId")
    inv("inv_parent_self", lambda s: s["parts"][1].__setitem__("parentId", "battery_a"), "parts[1].parentId")

    def cycle3(s):
        s["parts"][1]["parentId"] = "battery_b"
        s["parts"][2]["parentId"] = "reflector"
        s["parts"][3]["parentId"] = "battery_a"
    inv("inv_parent_cycle", cycle3, "parts[1].parentId")
    inv("inv_position_out_of_bounds", lambda s: s["parts"][1].__setitem__("position", [1.5, 0, 0]), "parts[1].position[0]")
    inv("inv_position_two_values", lambda s: s["parts"][1].__setitem__("position", [0, 0]), "parts[1].position")
    inv("inv_rotation_huge", lambda s: s["parts"][1].__setitem__("rotationDeg", [0, 720, 0]), "parts[1].rotationDeg[1]")
    inv("inv_explode_negative", lambda s: s["parts"][1].__setitem__("explodeDistance", -0.1), "parts[1].explodeDistance")
    inv("inv_explode_too_far", lambda s: s["parts"][1].__setitem__("explodeDistance", 1.5), "parts[1].explodeDistance")
    inv("inv_zero_axis", lambda s: s["parts"][1].__setitem__("explodeAxis", [0, 0, 0]), "parts[1].explodeAxis")
    inv("inv_box_missing_size", lambda s: s["parts"][1].update(primitive="box", params={}), "parts[1].params.size")
    inv("inv_box_huge", lambda s: s["parts"][1].update(primitive="box", params={"size": [3, 0.1, 0.1]}), "parts[1].params.size[0]")
    inv("inv_box_corner_too_big", lambda s: s["parts"][1].update(primitive="box", params={"size": [0.1, 0.1, 0.1], "cornerRadius": 0.2}), "parts[1].params.cornerRadius")
    inv("inv_cylinder_missing_height", lambda s: s["parts"][1].__setitem__("params", {"radius": 0.01}), "parts[1].params.height")
    inv("inv_sphere_zero_radius", lambda s: s["parts"][4].__setitem__("params", {"radius": 0}), "parts[4].params.radius")
    inv("inv_torus_inverted", lambda s: s["parts"][1].update(primitive="torus", params={"outerRadius": 0.01, "innerRadius": 0.02}), "parts[1].params.innerRadius")
    inv("inv_capsule_too_short", lambda s: s["parts"][1].update(primitive="capsule", params={"radius": 0.03, "height": 0.04}), "parts[1].params.height")
    inv("inv_gear_few_teeth", lambda s: s["parts"][1].update(primitive="gear", params={"radius": 0.03, "thickness": 0.01, "teeth": 3, "toothDepth": 0.005}), "parts[1].params.teeth")
    inv("inv_gear_deep_teeth", lambda s: s["parts"][1].update(primitive="gear", params={"radius": 0.03, "thickness": 0.01, "teeth": 12, "toothDepth": 0.05}), "parts[1].params.toothDepth")
    inv("inv_gear_missing_teeth", lambda s: s["parts"][1].update(primitive="gear", params={"radius": 0.03, "thickness": 0.01, "toothDepth": 0.005}), "parts[1].params.teeth")
    inv("inv_blank_name", lambda s: s["parts"][1].__setitem__("name", "   "), "parts[1].name")
    inv("inv_long_function", lambda s: s["parts"][1].__setitem__("function", "a" * 10000), "parts[1].function")
    inv("inv_long_title", lambda s: s.__setitem__("title", "t" * 61), "title")
    inv("inv_long_caption", lambda s: s["steps"][0].__setitem__("caption", "c" * 161), "steps[0].caption")
    inv("inv_quiz_two_items", lambda s: s.__setitem__("quiz", s["quiz"][:2]), "quiz")
    inv("inv_quiz_three_options", lambda s: s["quiz"][0].__setitem__("options", ["a", "b", "c"]), "quiz[0].options")
    inv("inv_quiz_answer_range", lambda s: s["quiz"][1].__setitem__("answerIndex", 4), "quiz[1].answerIndex")
    inv("inv_quiz_blank_option", lambda s: s["quiz"][2]["options"].__setitem__(1, ""), "quiz[2].options[1]")

    # ---- v1.1: motion, tour, real size ----
    def with_motion(sp):
        sp["realSizeMeters"] = 0.17
        sp["motion"] = {"label": "Click on", "drivers": [
            {"partId": "battery_a", "kind": "spin", "axis": [1, 0, 0], "ratio": 1},
            {"partId": "reflector", "kind": "orbit", "axis": [1, 0, 0], "ratio": 0.5, "pivot": [0, 0, 0]},
            {"partId": "led", "kind": "swing", "axis": [0, 0, 1], "ratio": 2, "amplitudeDeg": 30},
            {"partId": "battery_b", "kind": "slide", "axis": [1, 0, 0], "ratio": 1, "amplitude": 0.01, "phaseDeg": 90},
        ]}
        sp["tour"] = [
            {"text": "A flashlight."},
            {"text": "Two cells in series.", "stepIndex": 0, "partIds": ["battery_a", "battery_b"]},
            {"text": "The head shapes the beam.", "stepIndex": 1, "partIds": ["reflector", "led"], "explode": 0.5},
        ]
    m.append(write("valid_v11_motion_tour", mutate(with_motion), "ok"))

    def inv11(name, fn, path):
        def f(sp):
            with_motion(sp)
            fn(sp)
        m.append(write(name, mutate(f), "invalid", path))

    inv11("inv_motion_unknown_part", lambda s: s["motion"]["drivers"][0].__setitem__("partId", "ghost"), "motion.drivers[0].partId")
    inv11("inv_motion_zero_axis", lambda s: s["motion"]["drivers"][0].__setitem__("axis", [0, 0, 0]), "motion.drivers[0].axis")
    inv11("inv_motion_ratio_huge", lambda s: s["motion"]["drivers"][0].__setitem__("ratio", 50), "motion.drivers[0].ratio")
    inv11("inv_motion_ratio_zero", lambda s: s["motion"]["drivers"][0].__setitem__("ratio", 0), "motion.drivers[0].ratio")
    inv11("inv_motion_orbit_no_pivot", lambda s: s["motion"]["drivers"][1].pop("pivot"), "motion.drivers[1].pivot")
    inv11("inv_motion_swing_no_angle", lambda s: s["motion"]["drivers"][2].pop("amplitudeDeg"), "motion.drivers[2].amplitudeDeg")
    inv11("inv_motion_slide_too_far", lambda s: s["motion"]["drivers"][3].__setitem__("amplitude", 0.9), "motion.drivers[3].amplitude")
    inv11("inv_motion_three_on_one", lambda s: s["motion"]["drivers"].extend([
        {"partId": "battery_a", "kind": "spin", "axis": [0, 1, 0], "ratio": 1},
        {"partId": "battery_a", "kind": "spin", "axis": [0, 0, 1], "ratio": 1}]), "motion.drivers[5].partId")
    inv11("inv_motion_blank_label", lambda s: s["motion"].__setitem__("label", " "), "motion.label")
    inv11("inv_tour_two_stops", lambda s: s.__setitem__("tour", s["tour"][:2]), "tour")
    inv11("inv_tour_bad_step", lambda s: s["tour"][1].__setitem__("stepIndex", 7), "tour[1].stepIndex")
    inv11("inv_tour_unknown_part", lambda s: s["tour"][1]["partIds"].append("ghost"), "tour[1].partIds[2]")
    inv11("inv_real_size_zero", lambda s: s.__setitem__("realSizeMeters", 0.001), "realSizeMeters")
    m.append(write("bad_motion_unknown_kind", mutate(lambda s: (with_motion(s), s["motion"]["drivers"][0].__setitem__("kind", "wobble"))), "malformed"))

    with open(os.path.join(OUT, "manifest.json"), "w") as fh:
        json.dump(m, fh, indent=2)
        fh.write("\n")
    print(f"wrote {len(m)} fixtures to {os.path.relpath(OUT, ROOT)}")
    write_geometry()


def write_geometry():
    """Geometry lint fixtures: each lists the issue codes both linters must report (exactly)."""
    out = os.path.join(OUT, "geometry")
    os.makedirs(out, exist_ok=True)
    for f in os.listdir(out):
        os.remove(os.path.join(out, f))
    cases = []

    def case(name, fn, codes):
        spec = mutate(fn)
        with open(os.path.join(out, f"{name}.json"), "w") as fh:
            json.dump(spec, fh, indent=2)
            fh.write("\n")
        cases.append({"file": f"{name}.json", "codes": sorted(codes)})

    case("geo_clean", lambda s: None, [])
    case("geo_coincident", lambda s: s["parts"].append(dict(s["parts"][1], id="battery_c", name="Battery C")),
         ["coincident", "no_separation"])
    # The outlier also drags the model's center, so the reflector now explodes inward relative to it.
    case("geo_floating", lambda s: s["parts"][4].__setitem__("position", [0.9, 0.9, 0]), ["floating", "inward_explode"])
    # Exploding inward drives the reflector into the body, so they also never separate.
    case("geo_inward", lambda s: s["parts"][3].__setitem__("explodeAxis", [-1, 0, 0]), ["inward_explode", "no_separation"])
    case("geo_stuck_step", lambda s: s["parts"][1].__setitem__("explodeDistance", 0), ["stuck_step"])

    def no_sep(sp):
        sp["parts"][2]["position"] = [-0.028, 0, 0]
        sp["parts"][2]["explodeDistance"] = 0.1
    case("geo_no_separation", no_sep, ["no_separation"])

    def separated_plates(sp):
        # Their bounding spheres overlap, but the two flat cells have a gap along X.
        for part in sp["parts"][1:3]:
            part.update(primitive="box", params={"size": [0.01, 0.06, 0.02]},
                        rotationDeg=[0, 0, 0], explodeDistance=0.16)
        sp["parts"][2]["position"] = [-0.01, 0, 0]
    case("geo_separated_plates", separated_plates, [])
    with open(os.path.join(out, "manifest.json"), "w") as fh:
        json.dump(cases, fh, indent=2)
        fh.write("\n")
    print(f"wrote {len(cases)} geometry fixtures")


if __name__ == "__main__":
    sys.exit(main())
