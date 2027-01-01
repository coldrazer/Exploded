#!/usr/bin/env python3
"""Generate the 24 curated SceneSpecs that ship inside the APK (app/src/main/assets/curated).

These are hand-authored teaching models: simplified geometry, accurate part names, order and
function. They make the app fully usable offline. Every file is validated by the Kotlin domain
tests (CuratedModelsTest) and by the proxy fixture rules.

Conventions (same as the schema): meters, +Y up, +Z toward the viewer; cylinders, cones,
capsules and gears are built along +Y; tori lie in the XZ plane; rotations are degrees X->Y->Z.
Run from the repo root:  python3 scripts/gen_curated.py
"""
import json
import math
import os
import sys
from exhibits import build_exhibits

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
OUT = os.path.join(ROOT, "app", "src", "main", "assets", "curated")

ALONG_X = (0, 0, 90)     # +Y axis turned to lie along X (tip of a cone points -X)
ALONG_X_TIP_POS = (0, 0, -90)  # same, but a cone's tip points +X
ALONG_Z = (90, 0, 0)     # +Y axis turned to lie along Z (faces the viewer)


class Model:
    def __init__(self, mid, title, prompt, summary, scale=1.0):
        self.id, self.title, self.prompt, self.summary, self.s = mid, title, prompt, summary, scale
        self.parts, self.steps, self.quiz = [], [], []

    def p(self, pid, name, prim, params, pos, color, axis, dist, fn, fail, rot=(0, 0, 0), parent=None):
        s = self.s
        scaled = {}
        for k, v in params.items():
            if k == "teeth":
                scaled[k] = v
            elif k == "size":
                scaled[k] = [round(x * s, 5) for x in v]
            else:
                scaled[k] = round(v * s, 5)
        part = {
            "id": pid, "name": name, "primitive": prim, "params": scaled,
            "position": [round(c * s, 5) for c in pos], "rotationDeg": list(rot), "colorToken": color,
            "explodeAxis": list(axis), "explodeDistance": round(dist * s, 5),
            "function": fn, "failureEffect": fail,
        }
        if parent:
            part["parentId"] = parent
        self.parts.append(part)

    def step(self, ids, caption):
        self.steps.append({"partIds": list(ids), "caption": caption})

    def q(self, question, options, answer, explanation):
        self.quiz.append({"question": question, "options": options, "answerIndex": answer, "explanation": explanation})

    def spec(self):
        out = {"schemaVersion": 1, "id": self.id, "title": self.title, "prompt": self.prompt,
               "summary": self.summary, "parts": self.parts, "steps": self.steps, "quiz": self.quiz}
        extra = EXTRAS.get(self.id)
        if extra:
            if extra.get("real"):
                out["realSizeMeters"] = extra["real"]
            if extra.get("drivers"):
                drivers = []
                for d in extra["drivers"]:
                    d = dict(d)
                    if "pivot" in d:
                        d["pivot"] = [round(c * self.s, 5) for c in d["pivot"]]
                    if "amplitude" in d:
                        d["amplitude"] = round(d["amplitude"] * self.s, 5)
                    d["axis"] = list(d["axis"])
                    drivers.append(d)
                out["motion"] = {"label": extra["label"], "drivers": drivers}
        return out


def norm(*v):
    n = math.sqrt(sum(c * c for c in v))
    return tuple(round(c / n, 4) for c in v)


def jet_engine():
    m = Model("jet_engine", "Turbofan jet engine", "How does a jet engine work?",
              "The fan pushes air around the core for thrust. Hot gas spins the turbines that drive the fan and compressors.")
    # Axial stations and drawing dimensions in millimetres. Each row follows the parts tray.
    def stage(pid, name, x, radius, length, fn, fail, color="metal", y=0, z=0):
        row, col = divmod(len(m.parts), 7)
        delta = ((col-3)*.164-x/1000, (1.5-row)*.154-y/1000, -z/1000)
        m.p(pid, name, "cylinder", {"radius": radius/1000, "height": length/1000},
            (x/1000, y/1000, z/1000), color, norm(*delta), math.hypot(*delta), fn, fail, ALONG_X)

    stage("intake", "Inlet lip", -226, 162, 54, "The rounded lip guides air into the fan even in a crosswind.",
          "Ice changes the inlet profile and distorts the flow reaching the fan.", "ceramic")
    stage("spinner", "Spinner", -244, 39, 60, "The curved nose guides air around the fan hub.",
          "An uneven buildup of ice shakes the fan.", "rubber")
    stage("fan", "Fan", -201, 147, 30, "The fan accelerates bypass air to produce most of the thrust.",
          "A damaged blade unbalances the rotor.", "rubber")
    stage("outlet_guide", "Fan outlet guide vanes", -177, 147, 18, "Fixed vanes straighten the swirling fan discharge.",
          "Bent vanes leave energy in the swirl and reduce thrust.")
    stage("nacelle", "Upper nacelle", 12, 160, 422, "The upper cowl encloses the bypass duct and absorbs fan noise.",
          "A loose latch lets the panel lift in flight.", "ceramic", y=80)
    stage("lower_cowl", "Lower nacelle", 12, 160, 422, "The lower cowl protects accessories and shapes the bypass stream.",
          "A cracked panel can flutter and damage its hinges.", "ceramic", y=-80)
    stage("fan_frame", "Fan support frame", -155, 145, 20, "Struts carry bearing loads into the outer case.",
          "A cracked strut can let the rotor move off center.")
    stage("lp_compressor", "Low-pressure compressor", -134, 89, 22, "The low-pressure shaft drives the first core compression stage.",
          "Poor compression reduces the air mass reaching the burner.")
    stage("lp_stator", "Booster stator", -114, 86, 16, "Stationary vanes slow the flow and raise static pressure.",
          "A bent vane feeds the next rotor at the wrong angle.")
    stage("booster", "Booster rotor", -94, 81, 24, "The second rotor adds energy before the high-pressure spool.",
          "Tip wear lets air leak back past the blades.")
    stage("hp_compressor", "High-pressure compressor", -54, 74, 56, "Closely spaced blade rows compress air before combustion.",
          "A stall can trigger a compressor surge.")
    stage("hp_stator", "Compressor guide ring", -19, 69, 14, "The stator redirects compressed air toward the last rotor.",
          "A blocked passage limits core airflow.")
    stage("rear_rotor", "Final compressor rotor", -4, 66, 16, "The last rotating stage raises the delivery pressure.",
          "Blade erosion lowers the pressure available for combustion.")
    stage("diffuser", "Diffuser case", 11, 73, 14, "Expanding passages slow air before it enters the burner.",
          "Separated flow makes the flame less stable.")
    stage("manifold", "Fuel injector manifold", 21, 77, 10, "The ring feeds fuel to injectors around the chamber.",
          "A blocked injector creates uneven heating.", "brass")
    stage("combustor", "Combustor", 61, 76, 72, "Fuel burns continuously inside a perforated annular liner.",
          "A flameout removes the energy driving the turbines.", "copper")
    stage("nozzle_guide", "Turbine nozzle guide vanes", 108, 75, 16, "Fixed nozzles accelerate hot gas toward the first turbine.",
          "Heat damage changes the angle of the gas jets.", "darkMetal")
    stage("hp_turbine", "High-pressure turbine", 126, 75, 20, "Hot gas turns the outer shaft and high-pressure compressor.",
          "Overheated blades stretch and can rub the casing.", "darkMetal")
    stage("lp_turbine", "Low-pressure turbine", 147, 81, 22, "The inner shaft carries turbine torque forward to the fan.",
          "The fan slows and most thrust disappears.", "darkMetal")
    stage("rear_turbine", "Final turbine stage", 170, 88, 24, "Longer blades extract more work as the gas expands.",
          "A cracked blade can cause severe vibration.")
    stage("exhaust_frame", "Exhaust frame", 192, 91, 20, "Radial struts support the rear bearing and centerbody.",
          "Distorted struts can misalign the rear bearing.")
    stage("shaft", "Low-pressure shaft", -9, 14, 392, "The long inner shaft connects the low-pressure turbine to the fan.",
          "A fracture disconnects the fan from its drive.")
    stage("hp_shaft", "High-pressure shaft", 26, 21, 210, "This hollow shaft turns independently around the fan shaft.",
          "Loss of torque stops the high-pressure compressor.")
    stage("bearing", "Fan bearing", -156, 35, 19, "Rolling elements support the shaft while allowing it to turn.",
          "Loss of lubrication overheats the races.")
    stage("gearbox", "Accessory gearbox", -76, 34, 80, "Gears transmit shaft power to pumps and generators.",
          "Broken teeth can interrupt oil circulation.", y=-94, z=54)
    stage("lines", "Fuel and oil lines", 3, 32, 210, "Separate pipes carry fuel and lubricant around the core.",
          "A leak starves a circuit and can expose liquid to hot metal.", y=-62, z=78)
    stage("nozzle", "Exhaust nozzle", 232, 94, 60, "The narrowing outlet accelerates the core exhaust.",
          "Distortion changes the exit area and reduces thrust.", "darkMetal")
    stage("exhaust_cone", "Exhaust cone", 267, 52, 130, "The centerbody guides exhaust around the rear hub.",
          "A dent increases turbulence and noise.", "darkMetal")
    m.step(["shaft", "hp_shaft", "bearing"], "Nest the two independent shafts and support the fan shaft in its bearing.")
    m.step(["lp_compressor", "lp_stator", "booster"], "Alternate rotating and stationary stages to compress the core flow.")
    m.step(["hp_compressor", "hp_stator", "rear_rotor", "diffuser"], "Fit the high-pressure stages and diffuser.")
    m.step(["manifold", "combustor"], "Feed the annular burner through a ring of injectors.")
    m.step(["nozzle_guide", "hp_turbine", "lp_turbine", "rear_turbine"], "Connect each turbine to its own spool.")
    m.step(["exhaust_frame", "nozzle", "exhaust_cone"], "Support the rear hub and shape the exhaust passage.")
    m.step(["gearbox", "lines"], "Connect the accessory drive and service lines.")
    m.step(["fan_frame", "outlet_guide", "fan", "spinner"], "Mount the fan ahead of the fixed vanes.")
    m.step(["nacelle", "lower_cowl", "intake"], "Close the cowls and fit the rounded intake lip.")
    m.q("In a modern high-bypass turbofan, where does most of the thrust come from?",
        ["The hot exhaust jet", "Air pushed by the fan around the core", "The combustor walls", "The spinner"], 1,
        "Most air bypasses the core; the fan accelerates it and that gives most of the thrust.")
    m.q("What drives the big fan at the front?",
        ["An electric motor", "The high-pressure turbine", "The low-pressure turbine, through a shaft", "The bypass air itself"], 2,
        "The low-pressure turbine at the back turns the fan through the inner shaft.")
    m.q("Why compress the air before burning fuel in it?",
        ["It cools the fuel", "Burning at high pressure extracts more work from the fuel", "It slows the engine down",
         "It stops the turbines from spinning"], 1,
        "Higher pressure before combustion raises thermal efficiency, so more fuel energy becomes useful work.")
    return m


def bicycle_hub():
    m = Model("bicycle_hub", "Bicycle rear hub", "How does a bicycle hub work?",
              "The axle stays still while the hub shell spins on two rings of ball bearings. Cones and locknuts set "
              "the bearing preload, and the freewheel lets the wheel coast while the pedals stop.")
    m.p("axle", "Axle", "cylinder", {"radius": 0.006, "height": 0.2}, (0, 0, 0), "metal", (0, 1, 0), 0,
        "Fixed to the frame; everything else turns around it.", "A bent axle makes the wheel wobble and grind.", ALONG_X)
    m.p("hub_shell", "Hub shell", "cylinder", {"radius": 0.025, "height": 0.1}, (0, 0, 0), "metal", (0, 1, 0), 0.12,
        "Spins with the wheel and holds the bearing cups.", "A cracked shell lets the bearings fall out of line.", ALONG_X)
    m.p("flange_left", "Left flange", "cylinder", {"radius": 0.045, "height": 0.006}, (-0.045, 0, 0), "metal", (-1, 0, 0), 0.03,
        "Anchors the left-side spokes.", "A torn flange releases spokes and the wheel goes out of true.", ALONG_X,
        parent="hub_shell")
    m.p("flange_right", "Right flange", "cylinder", {"radius": 0.045, "height": 0.006}, (0.045, 0, 0), "metal", (1, 0, 0), 0.03,
        "Anchors the drive-side spokes.", "Drive-side spokes lose tension and break.", ALONG_X, parent="hub_shell")
    for side, sx in (("left", -1), ("right", 1)):
        m.p(f"bearing_{side}", f"{side.title()} ball bearings", "torus", {"outerRadius": 0.016, "innerRadius": 0.008},
            (0.05 * sx, 0, 0), "accent", (sx, 0, 0), 0.1,
            "Steel balls roll between cup and cone, so the shell turns with rolling, not sliding, friction.",
            "Dry or pitted balls make the hub rough and slow.", ALONG_X)
        m.p(f"cone_{side}", f"{side.title()} cone", "cone", {"radius": 0.014, "height": 0.015}, (0.062 * sx, 0, 0), "metal",
            (sx, 0, 0), 0.16, "Threads onto the axle and forms the inner bearing race.",
            "Too tight and the hub drags; too loose and the wheel knocks side to side.",
            ALONG_X_TIP_POS if sx < 0 else ALONG_X)
        m.p(f"locknut_{side}", f"{side.title()} locknut", "cylinder", {"radius": 0.011, "height": 0.006}, (0.075 * sx, 0, 0),
            "darkMetal", (sx, 0, 0), 0.22, "Jams against the cone so the bearing adjustment can't drift.",
            "The cone backs off and the bearings loosen while riding.", ALONG_X)
    m.p("freewheel", "Freewheel", "gear", {"radius": 0.035, "thickness": 0.02, "teeth": 18, "toothDepth": 0.006},
        (0.085, 0, 0), "brass", (0, 0, 1), 0.14,
        "Spring-loaded pawls engage a ratchet when you pedal and click past it when you coast.",
        "Slipping pawls let the pedals spin without driving the wheel.", ALONG_X)
    m.step(["bearing_left", "bearing_right"], "Grease the cups and lay in both rings of balls.")
    m.step(["cone_left", "cone_right"], "Thread the cones on until the bearings turn smoothly with no play.")
    m.step(["locknut_left", "locknut_right"], "Lock each cone with its locknut.")
    m.step(["freewheel"], "Thread the freewheel onto the drive side.")
    m.q("Why do hubs use balls between the cup and the cone?",
        ["To add weight", "Rolling friction is far lower than sliding friction", "To hold the spokes", "To make the clicking sound"], 1,
        "Balls roll instead of sliding, so very little energy is lost to friction.")
    m.q("What lets the wheel keep spinning when you stop pedaling?",
        ["The locknuts", "The flanges", "Pawls and a ratchet in the freewheel", "The axle"], 2,
        "The pawls only grip in the driving direction and slip past the ratchet when you coast.")
    m.q("What happens if the cones are adjusted too tight?",
        ["The wheel wobbles", "The hub drags and the bearings wear fast", "Spokes loosen", "The freewheel stops clicking"], 1,
        "Too much preload crushes the balls into the races, adding drag and wear.")
    return m


def ballpoint_pen():
    m = Model("ballpoint_pen", "Click ballpoint pen", "How does a click pen work?",
              "A tiny ball in the refill tip rolls ink onto the paper. Each click turns a cam a fraction of a turn, "
              "which alternately latches the refill out and releases it back in against a spring.", scale=2)
    m.p("barrel_lower", "Lower barrel", "cylinder", {"radius": 0.006, "height": 0.07}, (0, -0.04, 0), "plastic", (0, 1, 0), 0,
        "The grip half of the body; it guides the refill.", "Without it the refill has nothing to push against.")
    m.p("nose_cone", "Nose cone", "cone", {"radius": 0.006, "height": 0.015}, (0, -0.083, 0), "plastic", (0, -1, 0), 0.04,
        "Narrows to center the refill tip.", "The tip wobbles and the line gets uneven.", (180, 0, 0))
    m.p("refill", "Ink refill", "cylinder", {"radius": 0.0025, "height": 0.11}, (0, -0.01, 0), "copper", (1, 0, 0), 0.04,
        "A tube of thick, oil-based ink that feeds the ball by gravity and capillary action.",
        "Empty or dried ink and the ball rolls dry.")
    m.p("ball", "Tungsten carbide ball", "sphere", {"radius": 0.0012}, (0, -0.066, 0), "accent", (0, -1, 0), 0.02,
        "Rolls across the paper, picking up ink on its back and laying it down in front.",
        "A lost or jammed ball means no ink or a blot.", parent="refill")
    m.p("spring", "Return spring", "cylinder", {"radius": 0.004, "height": 0.02}, (0, -0.055, 0), "metal", (1, 0, 0), 0.09,
        "Pushes the refill back inside when the latch releases.", "The tip stays out and marks your pocket.")
    m.p("cam", "Rotating cam", "gear", {"radius": 0.004, "thickness": 0.008, "teeth": 8, "toothDepth": 0.0012},
        (0, 0.047, 0), "accent", (1, 0, 0), 0.06,
        "Turns a step with each click so it alternately catches on a ledge or drops into a slot.",
        "Worn cam teeth stop latching and the tip won't stay out.")
    m.p("barrel_upper", "Upper barrel", "cylinder", {"radius": 0.0065, "height": 0.06}, (0, 0.03, 0), "plastic", (0, 1, 0), 0.06,
        "Holds the click mechanism and the ledges the cam locks against.", "The mechanism has no ledges to latch on.")
    m.p("clicker", "Plunger", "cylinder", {"radius": 0.004, "height": 0.025}, (0, 0.07, 0), "plastic", (0, 1, 0), 0.1,
        "The button you press; it pushes the cam down and rotates it.", "No way to extend the tip.")
    m.p("clip", "Pocket clip", "box", {"size": [0.002, 0.045, 0.004]}, (0.008, 0.035, 0), "metal", (1, 0, 0), 0.03,
        "Spring steel that grips a pocket edge.", "The pen falls out of your pocket.", parent="barrel_upper")
    m.step(["refill", "ball"], "The refill, with its ball tip, drops into the lower barrel.")
    m.step(["spring"], "The spring slides over the refill tip.")
    m.step(["cam", "clicker"], "The cam and plunger stack on top of the refill.")
    m.step(["barrel_upper", "clip", "nose_cone"], "Screw the barrel halves together and add the clip and nose.")
    m.q("Why doesn't the ink just pour out of the tip?",
        ["The ball and thick ink seal the opening", "A valve closes", "The spring blocks it", "The clip holds it"], 0,
        "The ball fits its socket tightly and the viscous ink only flows when the ball rolls.")
    m.q("How does one click extend the tip and the next retract it?",
        ["Two separate springs", "A cam rotates and alternately latches and releases", "Magnets", "Air pressure"], 1,
        "Each press turns the cam; one position catches a ledge, the next drops into a slot.")
    m.q("What brings the tip back inside the barrel?",
        ["Gravity", "The return spring", "The clip", "The ink"], 1,
        "When the cam releases, the spring pushes the refill back up.")
    return m


def padlock():
    m = Model("padlock", "Pin tumbler padlock", "How does a lock and key work?",
              "Spring-loaded pin stacks cross the gap between the plug and the body. The right key lifts every split "
              "to the shear line so the plug can turn and the cam releases the shackle.", scale=3)
    m.p("body", "Lock body", "box", {"size": [0.06, 0.05, 0.025], "cornerRadius": 0.004}, (0, 0, 0), "brass", (0, 1, 0), 0,
        "Houses the pin chambers and the shackle locking bolt.", "An open body exposes the pins to picking.")
    m.p("shackle", "Shackle", "torus", {"outerRadius": 0.025, "innerRadius": 0.019}, (0, 0.035, 0), "metal", (0, 1, 0), 0.08,
        "Hardened loop held in the body by the locking bolt.", "A cut shackle defeats the lock regardless of the pins.",
        ALONG_Z)
    m.p("plug", "Plug", "cylinder", {"radius": 0.008, "height": 0.025}, (0, -0.01, 0), "accent", (0, 0, 1), 0.1,
        "The cylinder the key goes into; it can only turn when no pin crosses its edge.",
        "A worn plug lets pins bind and the key sticks.", ALONG_Z)
    for i, z in enumerate((-0.008, 0, 0.008), start=1):
        m.p(f"key_pin_{i}", f"Key pin {i}", "cylinder", {"radius": 0.0015, "height": 0.006}, (0, -0.006, z), "brass",
            (0, 1, 0), 0.03, "Rides on the key; its length is matched to one cut of the right key.",
            "Wrong length and the matching key no longer opens the lock.", parent="plug")
        m.p(f"driver_pin_{i}", f"Driver pin {i}", "cylinder", {"radius": 0.0015, "height": 0.006}, (0, 0.003, z), "metal",
            (0, 1, 0), 0.06, "Sits above the key pin and blocks the shear line when the wrong key is in.",
            "A missing driver lets the plug turn with almost any key.")
        m.p(f"spring_{i}", f"Pin spring {i}", "cylinder", {"radius": 0.0012, "height": 0.006}, (0, 0.011, z), "metal",
            (0, 1, 0), 0.09, "Pushes the pin stack down against the key.", "A weak spring leaves the pins loose and pickable.")
    m.p("cam", "Cam", "box", {"size": [0.012, 0.004, 0.004]}, (0, -0.01, -0.016), "darkMetal", (0, 0, -1), 0.05,
        "Turns with the plug and pulls the locking bolt out of the shackle notch.",
        "The plug turns but the shackle stays locked.", parent="plug")
    m.step(["plug", "cam"], "Slide the plug into the body and fix the cam to its back.")
    m.step(["key_pin_1", "key_pin_2", "key_pin_3"], "Drop the key pins into the plug's holes.")
    m.step(["driver_pin_1", "driver_pin_2", "driver_pin_3"], "Driver pins go on top, crossing the shear line.")
    m.step(["spring_1", "spring_2", "spring_3"], "Springs press each stack down.")
    m.step(["shackle"], "Insert the shackle; the bolt catches its notch.")
    m.q("What is the shear line?",
        ["The edge of the key", "The gap between the plug and the body", "The top of the springs", "Where the shackle bends"], 1,
        "The plug can only rotate when every pin split lines up with this gap.")
    m.q("What does the correct key actually do?",
        ["Pushes the springs out", "Lifts each pin stack so its split sits exactly at the shear line", "Unscrews the plug",
         "Magnetizes the pins"], 1, "Each cut height matches one key pin length.")
    m.q("Why are there springs above the pins?",
        ["To push pins back down so the wrong key leaves them blocking", "To make noise", "To hold the shackle", "To turn the cam"], 0,
        "Springs reset the stacks so a driver pin always blocks the shear line without the right key.")
    return m


def v8_engine():
    m = Model("v8_engine", "V8 engine", "How does a V8 engine work?",
              "Eight pistons in two banks at 90 degrees run the four-stroke cycle. Their up-and-down push turns one "
              "crankshaft, and firing is spread so the engine delivers a power stroke every 90 degrees of rotation.")
    m.p("block", "Engine block", "box", {"size": [0.16, 0.1, 0.26], "cornerRadius": 0.01}, (0, 0, 0), "darkMetal", (0, 1, 0), 0,
        "Cast housing with the eight cylinder bores and coolant passages.", "A cracked block leaks coolant and loses compression.")
    m.p("crankshaft", "Crankshaft", "cylinder", {"radius": 0.015, "height": 0.3}, (0, -0.04, 0), "metal", (0, -1, 0), 0.12,
        "Offset throws turn the pistons' straight push into rotation.", "A broken crank ends all output.", ALONG_Z)
    left = norm(-1, 1, 0)
    right = norm(1, 1, 0)
    for i, z in enumerate((-0.105, -0.045, 0.015, 0.075), start=1):
        m.p(f"piston_l{i}", f"Left piston {i}", "cylinder", {"radius": 0.022, "height": 0.03}, (-0.06, 0.06, z), "metal",
            left, 0.12, "Rides in its bore; burning fuel above it pushes it down on the power stroke.",
            "Worn rings let gas blow past and the cylinder loses power.", (0, 0, 45))
    for i, z in enumerate((-0.075, -0.015, 0.045, 0.105), start=1):
        m.p(f"piston_r{i}", f"Right piston {i}", "cylinder", {"radius": 0.022, "height": 0.03}, (0.06, 0.06, z), "metal",
            right, 0.12, "Rides in its bore; burning fuel above it pushes it down on the power stroke.",
            "Worn rings let gas blow past and the cylinder loses power.", (0, 0, -45))
    m.p("head_left", "Left cylinder head", "box", {"size": [0.05, 0.03, 0.26]}, (-0.1, 0.1, 0), "metal", left, 0.2,
        "Seals the left bank and holds the valves that let air in and exhaust out.",
        "A blown head gasket mixes coolant and combustion gas.", (0, 0, 45))
    m.p("head_right", "Right cylinder head", "box", {"size": [0.05, 0.03, 0.26]}, (0.1, 0.1, 0), "metal", right, 0.2,
        "Seals the right bank and holds its valves.", "Burnt valves leak compression in that cylinder.", (0, 0, -45))
    m.p("intake_manifold", "Intake manifold", "box", {"size": [0.08, 0.03, 0.22]}, (0, 0.13, 0), "accent", (0, 1, 0), 0.22,
        "Sits in the V and splits incoming air evenly among the eight cylinders.",
        "A leak lets in unmetered air and the engine idles rough.")
    m.p("oil_pan", "Oil pan", "box", {"size": [0.16, 0.04, 0.26]}, (0, -0.1, 0), "darkMetal", (0, -1, 0), 0.2,
        "Holds the oil the pump circulates to bearings and cylinder walls.", "Lose the oil and the bearings seize.")
    m.p("flywheel", "Flywheel", "gear", {"radius": 0.08, "thickness": 0.015, "teeth": 40, "toothDepth": 0.006},
        (0, -0.04, -0.17), "accent", (0, 0, -1), 0.15,
        "Heavy disc that smooths the pulses between power strokes; its teeth mesh with the starter.",
        "Rough running and no way for the starter to crank the engine.", ALONG_Z)
    m.step(["crankshaft"], "Lay the crankshaft into the main bearings under the block.")
    m.step([f"piston_l{i}" for i in range(1, 5)], "Fit the four left-bank pistons.")
    m.step([f"piston_r{i}" for i in range(1, 5)], "Fit the four right-bank pistons.")
    m.step(["head_left", "head_right"], "Bolt on both cylinder heads.")
    m.step(["intake_manifold"], "Drop the intake manifold into the V.")
    m.step(["oil_pan", "flywheel"], "Seal the oil pan underneath and bolt the flywheel to the crank.")
    m.q("What is the correct order of the four strokes?",
        ["Power, intake, exhaust, compression", "Intake, compression, power, exhaust", "Compression, intake, power, exhaust",
         "Intake, power, compression, exhaust"], 1, "Draw air and fuel in, squeeze it, burn it to push the piston, push exhaust out.")
    m.q("What turns the pistons' up-and-down motion into rotation?",
        ["The flywheel", "The intake manifold", "The crankshaft", "The cylinder heads"], 2,
        "Connecting rods push on offset crank throws, like legs on bicycle pedals.")
    m.q("Why arrange eight cylinders in a V?",
        ["It is cheaper than any other layout", "It keeps the engine short and spreads power strokes evenly",
         "It makes the engine air-cooled", "It removes the need for a crankshaft"], 1,
        "Two banks share one short crankshaft, and eight cylinders fire every 90 degrees.")
    return m


def camera_lens():
    m = Model("camera_lens", "Camera lens", "How does a camera lens work?",
              "Groups of glass elements bend light to form a sharp image on the sensor. An iris of blades sets how much "
              "light gets through, and a motor shifts the focusing group to bring near or far subjects into focus.", scale=2)
    m.p("barrel", "Barrel", "cylinder", {"radius": 0.035, "height": 0.08}, (0, 0, 0), "darkMetal", (0, 1, 0), 0,
        "Holds every element in exact alignment.", "Knocked out of line, elements give a soft or tilted image.", ALONG_Z)
    m.p("mount", "Bayonet mount", "torus", {"outerRadius": 0.033, "innerRadius": 0.025}, (0, 0, -0.045), "metal", (0, 0, -1), 0.06,
        "Locks the lens to the camera and carries its electrical contacts.",
        "A loose mount loses communication and focus.", ALONG_Z)
    m.p("rear_element", "Rear group", "cylinder", {"radius": 0.018, "height": 0.006}, (0, 0, -0.03), "glass", (0, 0, -1), 0.13,
        "Final elements that project the image to fill the sensor.", "Smudges here soften the whole picture.", ALONG_Z)
    m.p("aperture", "Aperture blades", "gear", {"radius": 0.02, "thickness": 0.002, "teeth": 9, "toothDepth": 0.004},
        (0, 0, -0.005), "accent", (0, 1, 0), 0.1,
        "Overlapping blades open or close to control light and depth of field.",
        "Sticky blades give wrong exposures.", ALONG_Z)
    m.p("af_motor", "Focus motor", "torus", {"outerRadius": 0.038, "innerRadius": 0.033}, (0, 0, -0.02), "copper", (0, -1, 0), 0.1,
        "A ring-shaped motor that moves the focusing group quickly and quietly.",
        "Autofocus hunts or stops; you must focus by hand.", ALONG_Z)
    m.p("middle_group", "Focusing group", "cylinder", {"radius": 0.022, "height": 0.01}, (0, 0, 0.01), "glass", (0, 0, 1), 0.09,
        "Slides along the axis to change the focus distance.", "The lens can't focus at some distances.", ALONG_Z)
    m.p("focus_ring", "Focus ring", "torus", {"outerRadius": 0.04, "innerRadius": 0.034}, (0, 0, 0.015), "rubber", (0, -1, 0), 0.18,
        "Lets you move the focusing group by hand.", "Manual focus is lost.", ALONG_Z)
    m.p("front_element", "Front element", "cylinder", {"radius": 0.03, "height": 0.008}, (0, 0, 0.036), "glass", (0, 0, 1), 0.16,
        "Large first element that gathers light from the scene.", "A scratch causes flare and lost contrast.", ALONG_Z)
    m.step(["rear_element", "mount"], "Seat the rear group and screw on the mount.")
    m.step(["aperture"], "Install the iris in the middle of the barrel.")
    m.step(["middle_group", "af_motor"], "Add the focusing group and its ring motor.")
    m.step(["focus_ring", "front_element"], "Fit the focus ring and the front element.")
    m.q("What does closing the aperture do?",
        ["Zooms in", "Lets in less light and deepens the zone of sharp focus", "Changes the color", "Moves the sensor"], 1,
        "A smaller opening reduces light and increases depth of field.")
    m.q("Why do lenses use many glass elements instead of one?",
        ["To weigh more", "To cancel color fringing and distortions a single lens would cause", "To block dust", "To make zooming possible"], 1,
        "Combining elements of different shapes and glasses corrects optical errors.")
    m.q("What changes when the lens focuses?",
        ["The aperture size", "A group of elements moves along the axis", "The mount rotates", "The glass changes shape"], 1,
        "Moving the focusing group changes where the image comes to a point.")
    return m


def mechanical_watch():
    m = Model("mechanical_watch", "Mechanical watch", "How does a mechanical watch keep time?",
              "A wound mainspring slowly turns a gear train. The escapement lets the train advance one tooth per swing "
              "of the balance wheel, whose steady oscillation sets the pace the hands move at.", scale=3)
    m.p("case", "Case", "cylinder", {"radius": 0.02, "height": 0.008}, (0, 0, 0), "metal", (0, 0, -1), 0,
        "Protects the movement from dust and knocks.", "Dust and moisture get in and stop the movement.", ALONG_Z)
    gears = [
        ("mainspring_barrel", "Mainspring barrel", 0.006, 30, (-0.008, 0.006, 0.0045), "brass", 0.03,
         "A coiled spring inside stores the energy from winding and turns the barrel's teeth.",
         "No stored energy; the watch stops."),
        ("center_wheel", "Center wheel", 0.005, 20, (0, 0, 0.0045), "brass", 0.04,
         "Turns once an hour and carries the minute hand.", "The hands stop moving."),
        ("third_wheel", "Third wheel", 0.004, 18, (0.006, 0.004, 0.0045), "brass", 0.05,
         "Steps the speed up between the center and fourth wheels.", "The train jams."),
        ("fourth_wheel", "Fourth wheel", 0.0035, 16, (0.008, -0.003, 0.0045), "brass", 0.06,
         "Turns once a minute and often carries the seconds hand.", "Seconds stop and the train jams."),
        ("escape_wheel", "Escape wheel", 0.003, 15, (0.004, -0.008, 0.0045), "accent", 0.07,
         "Its pointed teeth give the pallet fork a push each tick.", "Without impulses the balance stops swinging."),
    ]
    for gid, name, r, teeth, pos, color, dist, fn, fail in gears:
        m.p(gid, name, "gear", {"radius": r, "thickness": 0.0012, "teeth": teeth, "toothDepth": 0.0008}, pos, color,
            (0, 0, 1), dist, fn, fail, ALONG_Z)
    m.p("pallet_fork", "Pallet fork", "box", {"size": [0.006, 0.0012, 0.0012]}, (0, -0.009, 0.005), "metal", (0, 0, 1), 0.08,
        "Rocks with the balance and releases the escape wheel one tooth at a time.", "The train runs freely and unwinds in seconds.")
    m.p("balance_wheel", "Balance wheel", "torus", {"outerRadius": 0.005, "innerRadius": 0.0042}, (-0.006, -0.009, 0.0055),
        "accent", (0, 0, 1), 0.09, "Swings back and forth at a steady rate on its hairspring; this is the timekeeper.",
        "The watch gains or loses time, or stops.", ALONG_Z)
    m.p("dial", "Dial", "cylinder", {"radius": 0.018, "height": 0.001}, (0, 0, 0.007), "ceramic", (0, 0, 1), 0.11,
        "Marked face you read the time from.", "Hard to read, but the movement keeps going.", ALONG_Z)
    m.p("hour_hand", "Hour hand", "box", {"size": [0.0012, 0.008, 0.001]}, (0, 0.004, 0.0082), "darkMetal", (0, 0, 1), 0.12,
        "Geared down 12 to 1 from the minute hand.", "You lose the hour.")
    m.p("minute_hand", "Minute hand", "box", {"size": [0.001, 0.013, 0.001]}, (0, 0.0065, 0.0094), "darkMetal", (0, 0, 1), 0.13,
        "Turns with the center wheel, once per hour.", "You lose the minutes.")
    m.p("crystal", "Crystal", "cylinder", {"radius": 0.019, "height": 0.0015}, (0, 0, 0.0108), "glass", (0, 0, 1), 0.15,
        "Clear cover that seals the front.", "Hands get bent and dust gets in.", ALONG_Z)
    m.p("crown", "Crown", "cylinder", {"radius": 0.002, "height": 0.004}, (0.022, 0, 0), "metal", (1, 0, 0), 0.03,
        "Turn it to wind the mainspring or pull it out to set the hands.", "No way to wind or set the watch.", ALONG_X)
    m.step(["mainspring_barrel"], "Seat the mainspring barrel: the power source.")
    m.step(["center_wheel", "third_wheel", "fourth_wheel"], "Add the gear train that carries power toward the escapement.")
    m.step(["escape_wheel", "pallet_fork", "balance_wheel"], "Install the escapement and balance: the regulator.")
    m.step(["dial", "hour_hand", "minute_hand"], "Fit the dial and press on the hands.")
    m.step(["crystal", "crown"], "Close it with the crystal and add the crown.")
    m.q("Which part actually sets the rate a mechanical watch keeps time at?",
        ["The mainspring", "The balance wheel and hairspring", "The crown", "The dial"], 1,
        "The balance swings at a steady frequency; everything else just counts those swings.")
    m.q("What does the escapement do?",
        ["Stores energy", "Lets the gear train advance one step per swing and kicks the balance", "Sets the hands", "Seals the case"], 1,
        "It releases the train in steps and gives the balance a small push each time.")
    m.q("Where does the watch's energy come from?",
        ["A battery", "Sunlight", "A wound mainspring", "The balance wheel"], 2,
        "Winding coils the mainspring, which slowly unwinds through the gear train.")
    return m


def dc_motor():
    m = Model("dc_motor", "Brushed DC motor", "How does an electric motor work?",
              "Current flows through coils on the spinning armature inside a magnetic field, which pushes the coils "
              "sideways. The commutator flips the current every half turn so the push always keeps the rotor turning.")
    m.p("shaft", "Shaft", "cylinder", {"radius": 0.004, "height": 0.16}, (0, 0, 0), "metal", (-1, 0, 0), 0.12,
        "Carries the armature and delivers the turning force.", "A bent shaft rubs and vibrates.", ALONG_X)
    m.p("armature", "Armature", "gear", {"radius": 0.025, "thickness": 0.05, "teeth": 12, "toothDepth": 0.006}, (0, 0, 0),
        "accent", (0, 1, 0), 0, "Laminated iron core wound with copper coils that become electromagnets.",
        "A burnt winding leaves a dead spot and the motor may not start.", ALONG_X)
    m.p("commutator", "Commutator", "cylinder", {"radius": 0.01, "height": 0.015}, (0.04, 0, 0), "copper", (1, 0, 0), 0.05,
        "Split copper ring that reverses current in each coil every half turn.",
        "Without reversal the rotor rocks back and forth instead of spinning.", ALONG_X)
    for side, sy in (("top", 1), ("bottom", -1)):
        m.p(f"magnet_{side}", f"{side.title()} magnet", "box", {"size": [0.06, 0.008, 0.04]}, (0, 0.032 * sy, 0), "ceramic",
            (0, sy, 0), 0.1, "Permanent ferrite magnet that supplies the steady magnetic field.",
            "Weak magnets mean weak torque and high current.")
        m.p(f"brush_{side}", f"{side.title()} brush", "box", {"size": [0.006, 0.008, 0.006]}, (0.04, 0.016 * sy, 0),
            "darkMetal", (0, sy, 0), 0.15, "Carbon block that slides on the commutator to feed in current.",
            "Worn-out brushes lose contact and the motor stops.")
    m.p("bearing_front", "Front bearing", "torus", {"outerRadius": 0.008, "innerRadius": 0.004}, (-0.052, 0, 0), "metal",
        (-1, 0, 0), 0.1, "Supports the shaft with low friction.", "Noise, heat and a wobbling shaft.", ALONG_X)
    m.p("housing", "Housing", "cylinder", {"radius": 0.04, "height": 0.1}, (0, 0, 0), "darkMetal", (0, 0, -1), 0.2,
        "Steel can that holds the magnets and completes their magnetic circuit.", "The field weakens and torque drops.", ALONG_X)
    m.p("end_cap", "End cap", "cylinder", {"radius": 0.04, "height": 0.008}, (0.056, 0, 0), "plastic", (1, 0, 0), 0.16,
        "Holds the brushes and rear bearing.", "Brushes lose pressure on the commutator.", ALONG_X)
    m.step(["commutator"], "Press the commutator onto the armature's shaft.")
    m.step(["bearing_front"], "Fit the front bearing.")
    m.step(["magnet_top", "magnet_bottom"], "Glue the two magnets inside the housing.")
    m.step(["housing"], "Slide the armature into the housing between the magnets.")
    m.step(["brush_top", "brush_bottom", "end_cap"], "Close the end cap with the brushes pressing on the commutator.")
    m.q("Why does the commutator matter?",
        ["It cools the motor", "It reverses coil current every half turn so the torque keeps the same direction",
         "It stores energy", "It holds the magnets"], 1, "Without it the rotor would stop at the point of balance.")
    m.q("What pushes the coils around?",
        ["Air pressure", "The force on current-carrying wire in a magnetic field", "Friction from the brushes", "Gravity"], 1,
        "Current in a magnetic field feels a sideways force.")
    m.q("Which part wears out first in a brushed motor?",
        ["The magnets", "The housing", "The carbon brushes", "The shaft"], 2,
        "Brushes slide on the spinning commutator and slowly wear away.")
    return m


def hard_drive():
    m = Model("hard_drive", "Hard disk drive", "How does a hard drive store data?",
              "Magnetic platters spin at thousands of RPM while a head flies nanometers above them on a cushion of air. "
              "A voice-coil motor swings the arm to the right track, and the head reads or flips tiny magnetic regions.")
    m.p("base_casting", "Base casting", "box", {"size": [0.1, 0.012, 0.146]}, (0, -0.01, 0), "metal", (0, 1, 0), 0,
        "Rigid aluminum frame that keeps every part aligned.", "Flex here throws the heads off track.")
    m.p("spindle_motor", "Spindle motor", "cylinder", {"radius": 0.012, "height": 0.012}, (0, 0, -0.025), "copper", (0, -1, 0), 0.07,
        "Spins the platters at a constant speed, often 5,400 or 7,200 RPM.", "The platters can't spin; the drive is dead.")
    for i, y in enumerate((0.002, 0.008), start=1):
        m.p(f"platter_{i}", f"Platter {i}", "cylinder", {"radius": 0.0475, "height": 0.0013}, (0, y, -0.025), "accent",
            (0, 1, 0), 0.06 + 0.05 * i, "Glass or aluminum disc coated with a magnetic layer that holds the bits.",
            "A scratch from a head crash destroys the data in that area.")
    m.p("actuator_arm", "Actuator arm", "box", {"size": [0.008, 0.002, 0.06]}, (0.035, 0.005, 0.03), "metal", (1, 0, 0), 0.09,
        "Swings the heads across the platters to reach any track.", "Heads can't move: data is unreachable.", (0, -30, 0))
    m.p("head", "Read/write head", "box", {"size": [0.003, 0.0012, 0.004]}, (0.02, 0.0045, 0.004), "accent", (0, 1, 0), 0.03,
        "Flies on an air cushion and senses or flips the magnetic direction of each bit.",
        "If it touches the platter: a head crash.", parent="actuator_arm")
    m.p("voice_coil", "Voice coil", "box", {"size": [0.02, 0.004, 0.015]}, (0.05, 0.004, 0.06), "copper", (1, 0, 0), 0.14,
        "A coil between strong magnets; current through it swings the arm precisely.", "The arm can't seek tracks.")
    m.p("magnet", "Voice coil magnet", "box", {"size": [0.025, 0.004, 0.02]}, (0.05, 0.01, 0.062), "darkMetal", (0, 1, 0), 0.14,
        "Neodymium magnet that the voice coil pushes against.", "No force to move the arm.")
    m.p("pcb", "Controller board", "box", {"size": [0.095, 0.002, 0.1]}, (0, -0.02, 0.02), "plastic", (0, -1, 0), 0.14,
        "Electronics that control the motors and turn magnetic signals into data.", "The drive doesn't respond.")
    m.p("lid", "Lid", "box", {"size": [0.1, 0.002, 0.146]}, (0, 0.018, 0), "metal", (0, 1, 0), 0.24,
        "Seals the drive so no dust gets between head and platter.", "A single dust speck can crash the head.")
    m.step(["spindle_motor"], "Mount the spindle motor in the base.")
    m.step(["platter_1", "platter_2"], "Stack the platters on the spindle.")
    m.step(["actuator_arm", "head"], "Install the actuator arm with its heads parked.")
    m.step(["voice_coil", "magnet"], "Add the voice coil and its magnet.")
    m.step(["pcb", "lid"], "Seal the lid and attach the controller board.")
    m.q("What keeps the head from touching the spinning platter?",
        ["A spring", "A thin cushion of air dragged along by the platter", "Magnets", "Oil"], 1,
        "The head is shaped like a wing and flies on the air moving with the disc.")
    m.q("How are bits stored on a platter?",
        ["As tiny holes", "As the direction of magnetization of small regions", "As charges in transistors", "As light patterns"], 1,
        "The head reads and sets magnetic direction, which encodes ones and zeros.")
    m.q("What moves the actuator arm?",
        ["A stepper motor", "A voice coil between magnets", "Air pressure", "The spindle motor"], 1,
        "Like a loudspeaker, current in the coil makes a force that swings the arm.")
    return m


def spark_plug():
    m = Model("spark_plug", "Spark plug", "How does a spark plug work?",
              "Thousands of volts reach the center electrode and jump the small gap to the ground electrode as a spark, "
              "igniting the fuel-air mixture. A ceramic insulator keeps that voltage from shorting to the metal shell.", scale=3)
    m.p("insulator", "Ceramic insulator", "cylinder", {"radius": 0.0055, "height": 0.05}, (0, 0.02, 0), "ceramic", (0, 1, 0), 0,
        "Alumina ceramic that keeps high voltage inside and sheds heat to the shell.",
        "A cracked insulator leaks the spark to ground: a misfire.")
    m.p("center_electrode", "Center electrode", "cylinder", {"radius": 0.0012, "height": 0.07}, (0, 0.0, 0), "copper", (1, 0, 0), 0.03,
        "Copper-cored rod that carries voltage to the tip.", "No spark at the gap.")
    m.p("terminal", "Terminal", "cylinder", {"radius": 0.003, "height": 0.012}, (0, 0.051, 0), "metal", (0, 1, 0), 0.06,
        "Where the ignition coil's lead clips on.", "A loose lead gives intermittent misfires.")
    m.p("shell_hex", "Shell hex", "gear", {"radius": 0.0105, "thickness": 0.008, "teeth": 6, "toothDepth": 0.002}, (0, -0.002, 0),
        "metal", (0, -1, 0), 0.05, "Steel shell you turn with a socket; it grounds the plug to the engine.",
        "Without a ground path there's no spark.")
    m.p("threads", "Threaded body", "cylinder", {"radius": 0.007, "height": 0.019}, (0, -0.0155, 0), "metal", (0, -1, 0), 0,
        "Screws into the cylinder head and seals combustion pressure.", "Stripped threads leak compression.",
        parent="shell_hex")
    m.p("ground_electrode", "Ground electrode", "box", {"size": [0.0015, 0.006, 0.003]}, (0.003, -0.028, 0), "metal", (0, -1, 0), 0.02,
        "Bent strap the spark jumps to; the gap width sets spark strength.", "Gap too wide and the spark may not jump.",
        parent="threads")
    m.p("gasket", "Sealing gasket", "torus", {"outerRadius": 0.009, "innerRadius": 0.0065}, (0, -0.0055, 0), "copper", (0, 0, 1), 0.04,
        "Crushes to seal the plug and carry heat into the cylinder head.", "Overheating and compression leaks.")
    m.step(["center_electrode"], "The center electrode runs down through the insulator.")
    m.step(["terminal"], "The terminal caps the top for the ignition lead.")
    m.step(["shell_hex", "threads", "ground_electrode"], "The steel shell crimps around the insulator; its strap is the ground.")
    m.step(["gasket"], "The gasket seals it into the engine.")
    m.q("What crosses the gap between the electrodes?",
        ["Fuel", "An electric spark", "Oil", "Exhaust"], 1, "High voltage ionizes the gap and a spark jumps across.")
    m.q("Why is the insulator ceramic?",
        ["It is cheap", "It resists very high voltage and heat", "It conducts electricity well", "It is magnetic"], 1,
        "Alumina ceramic insulates tens of kilovolts at combustion temperatures.")
    m.q("What happens if the gap is too wide?",
        ["More power always", "The coil may not supply enough voltage to jump it, causing misfires", "The plug cools", "Nothing"], 1,
        "A wider gap needs more voltage; past a point the spark fails.")
    return m


def gearbox():
    m = Model("gearbox", "Two-stage gearbox", "How does a gearbox work?",
              "A small pinion drives a larger gear, trading speed for torque. Two stages in a row multiply: 30/12 times "
              "36/12 gives a 7.5 to 1 reduction, so the output turns 7.5 times slower with about 7.5 times the torque.")
    m.p("housing_bottom", "Lower housing", "box", {"size": [0.2, 0.06, 0.1]}, (0, -0.04, 0), "darkMetal", (0, 1, 0), 0,
        "Holds the shaft bearings exactly the right distance apart and contains the oil.",
        "Misaligned shafts make gears wear and whine.")
    m.p("input_shaft", "Input shaft", "cylinder", {"radius": 0.006, "height": 0.14}, (-0.06, 0.02, 0), "metal", (0, 1, 0), 0.1,
        "Connects to the motor and turns fast with low torque.", "Nothing drives the gear train.", ALONG_Z)
    m.p("input_pinion", "Input pinion (12T)", "gear", {"radius": 0.015, "thickness": 0.02, "teeth": 12, "toothDepth": 0.003},
        (-0.06, 0.02, 0.02), "accent", (0, 1, 0), 0, "Small driving gear of the first stage.", "First stage stops.", ALONG_Z,
        parent="input_shaft")
    m.p("intermediate_shaft", "Intermediate shaft", "cylinder", {"radius": 0.006, "height": 0.14}, (-0.01, 0.02, 0), "metal",
        (0, 1, 0), 0.16, "Links the two stages.", "Power stops between stages.", ALONG_Z)
    m.p("intermediate_gear", "First-stage gear (30T)", "gear", {"radius": 0.035, "thickness": 0.02, "teeth": 30, "toothDepth": 0.004},
        (-0.01, 0.02, 0.02), "metal", (0, 1, 0), 0, "Driven by the pinion: 30/12 = 2.5x slower.", "First stage stops.", ALONG_Z,
        parent="intermediate_shaft")
    m.p("intermediate_pinion", "Second-stage pinion (12T)", "gear", {"radius": 0.015, "thickness": 0.02, "teeth": 12, "toothDepth": 0.003},
        (-0.01, 0.02, -0.02), "metal", (0, 1, 0), 0, "Drives the output gear on the same shaft as the first-stage gear.",
        "Second stage stops.", ALONG_Z, parent="intermediate_shaft")
    m.p("output_shaft", "Output shaft", "cylinder", {"radius": 0.008, "height": 0.14}, (0.045, 0.02, 0), "metal", (0, 1, 0), 0.22,
        "Delivers slow, high-torque rotation to the load.", "The load isn't driven.", ALONG_Z)
    m.p("output_gear", "Output gear (36T)", "gear", {"radius": 0.04, "thickness": 0.02, "teeth": 36, "toothDepth": 0.004},
        (0.045, 0.02, -0.02), "accent", (0, 1, 0), 0, "Driven by the second pinion: 36/12 = 3x slower.", "Output stops.", ALONG_Z,
        parent="output_shaft")
    m.p("housing_top", "Cover", "box", {"size": [0.2, 0.02, 0.1]}, (0, 0.075, 0), "glass", (0, 1, 0), 0.32,
        "Seals in the oil and keeps dirt out.", "Oil leaks out and the gears wear quickly.")
    m.step(["input_shaft", "input_pinion"], "Set the input shaft with its pinion into its bearings.")
    m.step(["intermediate_shaft", "intermediate_gear", "intermediate_pinion"], "Add the intermediate shaft: big gear meshes, small pinion behind.")
    m.step(["output_shaft", "output_gear"], "Drop in the output shaft so its gear meshes with the second pinion.")
    m.step(["housing_top"], "Bolt on the cover and fill with oil.")
    m.q("What is the total ratio of this gearbox?",
        ["2.5 : 1", "3 : 1", "5.5 : 1", "7.5 : 1"], 3, "Stage ratios multiply: 2.5 x 3 = 7.5.")
    m.q("When a gearbox slows the output down, what happens to torque (ignoring losses)?",
        ["It drops by the same ratio", "It rises by about the same ratio", "It stays the same", "It becomes zero"], 1,
        "Power is speed times torque, so slowing down multiplies torque.")
    m.q("Why use two stages instead of one giant gear?",
        ["It looks better", "One 7.5:1 stage needs a huge gear; two stages stay compact", "Two stages are always faster",
         "It removes the need for oil"], 1, "Splitting the ratio keeps gears small and the box compact.")
    return m


def centrifugal_pump():
    m = Model("centrifugal_pump", "Centrifugal pump", "How does a water pump work?",
              "A motor spins the impeller; its vanes fling water outward, giving it speed. The spiral volute then slows "
              "that water down, turning the speed into pressure, while fresh water is drawn into the center eye.")
    m.p("volute", "Volute casing", "torus", {"outerRadius": 0.09, "innerRadius": 0.045}, (0, 0, 0), "darkMetal", (0, 1, 0), 0,
        "Spiral passage that widens around the impeller to turn water speed into pressure.",
        "A cracked volute leaks and loses pressure.", ALONG_Z)
    m.p("outlet", "Discharge outlet", "cylinder", {"radius": 0.02, "height": 0.07}, (0.06, 0.09, 0), "darkMetal", (0, 1, 0), 0.06,
        "Where pressurized water leaves the pump.", "Blocked outlet: no flow and the pump overheats.")
    m.p("motor", "Motor", "cylinder", {"radius": 0.05, "height": 0.1}, (0, 0, -0.13), "darkMetal", (0, 0, -1), 0.24,
        "Electric motor that spins the shaft.", "No rotation, no pumping.", ALONG_Z)
    m.p("shaft", "Shaft", "cylinder", {"radius": 0.006, "height": 0.12}, (0, 0, -0.05), "metal", (0, 0, -1), 0.1,
        "Carries torque from the motor to the impeller.", "A sheared shaft stops the impeller.", ALONG_Z)
    m.p("seal", "Mechanical seal", "torus", {"outerRadius": 0.015, "innerRadius": 0.008}, (0, 0, -0.015), "ceramic", (0, 0, -1), 0.16,
        "Two polished faces rub together to stop water leaking along the shaft.", "Water drips along the shaft into the motor.",
        ALONG_Z)
    m.p("impeller", "Impeller", "gear", {"radius": 0.045, "thickness": 0.015, "teeth": 8, "toothDepth": 0.015}, (0, 0, 0.005),
        "accent", (0, 0, 1), 0.14, "Curved vanes spin the water and throw it outward.",
        "Worn or clogged vanes cut flow and pressure.", ALONG_Z)
    m.p("wear_ring", "Wear ring", "torus", {"outerRadius": 0.025, "innerRadius": 0.02}, (0, 0, 0.02), "brass", (0, 0, 1), 0.2,
        "Tight replaceable gap that stops pressurized water leaking back to the eye.",
        "Internal leakage: the pump runs but delivers less.", ALONG_Z)
    m.p("inlet_cover", "Suction cover", "cylinder", {"radius": 0.05, "height": 0.01}, (0, 0, 0.03), "metal", (0, 0, 1), 0.26,
        "Closes the front of the casing and guides water to the impeller eye.", "The pump can't hold suction.", ALONG_Z)
    m.p("inlet_pipe", "Suction inlet", "cylinder", {"radius": 0.022, "height": 0.06}, (0, 0, 0.065), "metal", (0, 0, 1), 0,
        "Feeds water into the center of the impeller.", "Starved inlet: cavitation and noise.", ALONG_Z, parent="inlet_cover")
    m.step(["motor", "shaft", "seal"], "Mount the motor, shaft and seal behind the casing.")
    m.step(["impeller"], "Key the impeller onto the shaft.")
    m.step(["wear_ring"], "Press in the wear ring.")
    m.step(["inlet_cover", "inlet_pipe"], "Close the front with the suction cover.")
    m.q("Where does the pressure increase mostly happen?",
        ["In the inlet pipe", "In the volute, as the fast water slows down", "In the motor", "In the seal"], 1,
        "The impeller adds speed; the widening volute converts that speed to pressure.")
    m.q("What is cavitation?",
        ["Rust in the casing", "Vapor bubbles forming at low pressure and collapsing violently", "A worn seal", "Too much flow"], 1,
        "When inlet pressure falls too low, water boils into bubbles that implode and erode the impeller.")
    m.q("Why must a centrifugal pump usually be primed (filled) before starting?",
        ["To cool the motor only", "Its impeller can't move air well enough to create suction", "To lubricate the outlet", "To test the seal"], 1,
        "Air is far less dense than water, so an empty impeller barely lowers the inlet pressure.")
    return m


def computer_mouse():
    m = Model("computer_mouse", "Optical mouse", "How does a computer mouse work?",
              "An LED lights the desk at a low angle and a tiny camera sensor takes thousands of pictures a second. "
              "By comparing how surface texture shifts between frames, it works out direction and distance moved.", scale=2)
    m.p("base_plate", "Base plate", "box", {"size": [0.06, 0.006, 0.11], "cornerRadius": 0.002}, (0, -0.012, 0), "plastic",
        (0, 1, 0), 0, "Bottom shell with the sensor window and glide feet.", "Scratched feet make the mouse drag.")
    m.p("pcb", "Circuit board", "box", {"size": [0.05, 0.0016, 0.09]}, (0, -0.006, 0), "plastic", (0, 1, 0), 0.04,
        "Connects the sensor, buttons, wheel and radio.", "Nothing reports to the computer.")
    m.p("sensor", "Optical sensor", "box", {"size": [0.012, 0.004, 0.012]}, (0, -0.003, 0), "accent", (0, 1, 0), 0.08,
        "A tiny camera and processor that compare surface images to measure motion.", "The cursor stops or jitters.")
    m.p("led", "Illumination LED", "sphere", {"radius": 0.002}, (0, -0.008, 0.012), "glass", (0, 0, 1), 0.04,
        "Lights the surface at a shallow angle so its texture casts tiny shadows.", "The sensor sees nothing to track.")
    m.p("lens", "Lens", "box", {"size": [0.014, 0.003, 0.02]}, (0, -0.011, 0.002), "glass", (0, -1, 0), 0.05,
        "Focuses the lit patch of desk onto the sensor.", "Blurry images and poor tracking.")
    m.p("scroll_wheel", "Scroll wheel", "cylinder", {"radius": 0.009, "height": 0.007}, (0, 0.01, -0.03), "rubber", (0, 1, 0), 0.12,
        "Turns an encoder that counts notches as scroll steps.", "Scrolling skips or stops.", ALONG_X)
    for side, sx in (("left", -1), ("right", 1)):
        m.p(f"switch_{side}", f"{side.title()} button switch", "box", {"size": [0.006, 0.004, 0.006]}, (0.012 * sx, 0.0, -0.035),
            "darkMetal", (sx, 1, 0), 0.06, "A micro switch that clicks closed when you press the button.",
            "Worn switches double-click or miss clicks.")
    m.p("battery", "AA battery", "cylinder", {"radius": 0.007, "height": 0.05}, (0, -0.001, 0.03), "copper", (1, 0, 0), 0.08,
        "Powers the sensor, LED and radio.", "Flat battery: the mouse goes to sleep.", ALONG_Z)
    m.p("top_shell", "Top shell", "box", {"size": [0.062, 0.03, 0.112], "cornerRadius": 0.012}, (0, 0.012, 0), "plastic",
        (0, 1, 0), 0.22, "Shaped shell with the button paddles.", "Buttons can't reach the switches.")
    m.step(["pcb"], "Screw the circuit board onto the base.")
    m.step(["sensor", "led", "lens"], "The sensor, LED and lens line up over the window.")
    m.step(["switch_left", "switch_right", "scroll_wheel"], "Button switches and the wheel sit at the front.")
    m.step(["battery"], "Drop in the battery.")
    m.step(["top_shell"], "Snap on the top shell.")
    m.q("How does an optical mouse detect movement?",
        ["A rolling ball", "Comparing rapid images of the surface", "GPS", "Measuring air flow"], 1,
        "It takes thousands of frames per second and tracks how the texture shifts.")
    m.q("Why does the LED shine at a shallow angle?",
        ["To save power", "So surface bumps cast shadows the sensor can track", "To look cool", "To warm the desk"], 1,
        "Grazing light exaggerates texture, giving the sensor features to follow.")
    m.q("Why do optical mice struggle on glass?",
        ["Glass is cold", "A clear, smooth surface has almost no texture to track", "Glass blocks radio", "Glass is magnetic"], 1,
        "With no visible texture, successive images look the same.")
    return m


def smartphone():
    m = Model("smartphone", "Smartphone", "What's inside a smartphone?",
              "A thin stack: cover glass and display on top, a metal frame holding the battery and logic board in the "
              "middle, cameras and back glass behind. The logic board's processor runs everything on battery power.", scale=2)
    m.p("frame", "Frame", "box", {"size": [0.075, 0.155, 0.008], "cornerRadius": 0.003}, (0, 0, 0), "metal", (0, 1, 0), 0,
        "Aluminum or steel band that gives the phone its strength and doubles as antennas.", "The phone bends and antennas detune.")
    m.p("logic_board", "Logic board", "box", {"size": [0.06, 0.05, 0.0015]}, (0, 0.045, 0.001), "accent", (0, 0, 1), 0.1,
        "Holds the processor, memory, modem and power chips.", "The phone won't turn on.")
    m.p("battery", "Lithium-ion battery", "box", {"size": [0.06, 0.09, 0.005]}, (0, -0.025, -0.0005), "darkMetal", (0, 0, -1), 0.07,
        "Stores energy chemically; a full charge runs the phone all day.", "Swelling or failure; the phone dies quickly.")
    m.p("rear_camera", "Rear camera", "cylinder", {"radius": 0.006, "height": 0.004}, (-0.022, 0.06, -0.003), "glass", (0, 0, -1), 0.16,
        "Lens and sensor module for photos and video.", "No rear photos.", ALONG_Z)
    m.p("front_camera", "Front camera", "cylinder", {"radius": 0.002, "height": 0.002}, (0, 0.07, 0.0028), "glass", (0, 0, 1), 0.14,
        "Selfie camera and face sensors behind the display.", "No video calls or face unlock.", ALONG_Z)
    m.p("speaker", "Speaker", "box", {"size": [0.012, 0.006, 0.003]}, (0.02, -0.072, 0), "darkMetal", (0, -1, 0), 0.05,
        "Turns electrical signals into sound.", "Silent ringtones and media.")
    m.p("haptic_motor", "Haptic motor", "box", {"size": [0.015, 0.008, 0.003]}, (-0.02, -0.072, 0), "metal", (0, -1, 0), 0.08,
        "A tiny linear motor that taps out vibrations.", "No vibration alerts or tactile feedback.")
    m.p("sim_tray", "SIM tray", "box", {"size": [0.012, 0.03, 0.0012]}, (0.0375, 0.02, 0), "metal", (1, 0, 0), 0.05,
        "Holds the SIM card that identifies you to the carrier.", "No cellular service.")
    m.p("display", "OLED display", "box", {"size": [0.072, 0.15, 0.0012]}, (0, 0, 0.0034), "darkMetal", (0, 0, 1), 0.18,
        "Millions of self-lit pixels plus the touch sensor layer.", "Black or unresponsive screen.")
    m.p("cover_glass", "Cover glass", "box", {"size": [0.074, 0.154, 0.001]}, (0, 0, 0.0046), "glass", (0, 0, 1), 0.24,
        "Hardened glass that protects the display.", "Cracks spread and touch may fail.")
    m.p("back_glass", "Back glass", "box", {"size": [0.074, 0.154, 0.001]}, (0, 0, -0.0046), "glass", (0, 0, -1), 0.12,
        "Closes the back and lets wireless charging pass through.", "Exposed internals and no wireless charging.")
    m.step(["logic_board"], "Mount the logic board in the frame.")
    m.step(["battery"], "Glue the battery beside it.")
    m.step(["rear_camera", "front_camera"], "Fit both camera modules.")
    m.step(["speaker", "haptic_motor", "sim_tray"], "Add the speaker, haptic motor and SIM tray.")
    m.step(["display", "cover_glass"], "Laminate the display and cover glass on the front.")
    m.step(["back_glass"], "Seal the back glass.")
    m.q("Why is the back often glass rather than metal?",
        ["It's lighter than air", "Metal would block wireless charging", "Glass is unbreakable", "It improves the camera"], 1,
        "Wireless charging uses a magnetic field that metal would block or absorb.")
    m.q("What does the frame often double as?",
        ["A heat pump", "Antennas", "A speaker", "A battery"], 1, "Segments of the metal band act as radio antennas.")
    m.q("What makes an OLED pixel light up?",
        ["A backlight behind it", "Organic material that emits light when current flows", "Reflected room light", "A laser"], 1,
        "Each OLED pixel makes its own light, so black pixels are simply off.")
    return m


def wind_turbine():
    m = Model("wind_turbine", "Wind turbine", "How does a wind turbine make electricity?",
              "Wind flowing over the shaped blades creates lift that turns the rotor. The slow main shaft drives a gearbox "
              "that speeds rotation up for the generator, and a yaw drive keeps the rotor facing into the wind.")
    m.p("tower", "Tower", "cylinder", {"radius": 0.02, "height": 0.5}, (0, -0.25, 0), "ceramic", (0, 1, 0), 0,
        "Lifts the rotor into stronger, steadier wind.", "Lower wind speeds mean far less power.")
    m.p("yaw_drive", "Yaw bearing", "gear", {"radius": 0.022, "thickness": 0.008, "teeth": 30, "toothDepth": 0.003}, (0.02, -0.006, 0),
        "darkMetal", (0, -1, 0), 0.06, "Geared ring that turns the nacelle to face the wind.",
        "The rotor can't track the wind and output drops.")
    m.p("main_shaft", "Main shaft", "cylinder", {"radius": 0.006, "height": 0.06}, (-0.025, 0.02, 0), "metal", (-1, 0, 0), 0.06,
        "Carries the rotor's slow, powerful rotation.", "The rotor turns but nothing is driven.", ALONG_X)
    m.p("gearbox", "Gearbox", "box", {"size": [0.04, 0.03, 0.03]}, (0.01, 0.02, 0), "metal", (0, 0, 1), 0.1,
        "Raises the shaft speed by around 100 times for the generator.", "A failed gearbox stops generation.")
    m.p("generator", "Generator", "cylinder", {"radius": 0.015, "height": 0.04}, (0.055, 0.02, 0), "copper", (0, 0, -1), 0.1,
        "Turns rotation into electricity using magnets and coils.", "The rotor spins but makes no power.", ALONG_X)
    m.p("nacelle", "Nacelle", "box", {"size": [0.12, 0.05, 0.05], "cornerRadius": 0.01}, (0.02, 0.02, 0), "glass", (0, 1, 0), 0.15,
        "Weatherproof housing for the drivetrain.", "Rain and ice damage the machinery.")
    m.p("hub", "Hub", "sphere", {"radius": 0.025}, (-0.06, 0.02, 0), "ceramic", (-1, 0, 0), 0.12,
        "Holds the blades and their pitch motors.", "Blades can't be held or pitched.")
    for i, ang in enumerate((0, 120, 240), start=1):
        d = (0, math.cos(math.radians(ang)), math.sin(math.radians(ang)))
        pos = (-0.06, 0.02 + 0.16 * d[1], 0.16 * d[2])
        m.p(f"blade_{i}", f"Blade {i}", "box", {"size": [0.012, 0.28, 0.004]}, pos, "accent" if i == 1 else "ceramic",
            tuple(round(c, 4) for c in d), 0.1, "Airfoil shape makes lift that turns the rotor.",
            "A damaged blade unbalances the rotor and it must stop.", (ang, 0, 0), parent="hub")
    m.step(["yaw_drive"], "Set the yaw bearing on top of the tower.")
    m.step(["main_shaft", "gearbox", "generator"], "Install the drivetrain: shaft, gearbox, generator.")
    m.step(["nacelle"], "Close the nacelle over it.")
    m.step(["hub"], "Lift the hub onto the main shaft.")
    m.step(["blade_1", "blade_2", "blade_3"], "Bolt on the three blades.")
    m.q("What makes the blades turn?",
        ["Wind pushing flat on them", "Lift from the airfoil shape, like a wing", "The generator", "The yaw drive"], 1,
        "Air flowing over the curved blade creates lift, which turns the rotor.")
    m.q("Why does a large turbine need a gearbox?",
        ["To slow the generator", "The rotor turns slowly; the generator needs much faster rotation", "To turn into the wind", "To brake"], 1,
        "Big rotors turn at around 10 to 20 RPM; generators want far more.")
    m.q("What is the theoretical maximum share of wind energy a turbine can capture?",
        ["About 25%", "About 59% (the Betz limit)", "100%", "About 90%"], 1,
        "Some air must keep flowing past, so no turbine can capture more than about 59%.")
    return m


def planetary_gearset():
    m = Model("planetary_gearset", "Planetary gearset", "How does a planetary gear work?",
              "A central sun gear drives three planet gears that also mesh with an outer ring. With the ring held still, "
              "the planets walk around it and turn their carrier slower than the sun, giving a compact, strong reduction.")
    m.p("ring_gear", "Ring gear", "torus", {"outerRadius": 0.1, "innerRadius": 0.085}, (0, 0, 0), "metal", (0, 1, 0), 0,
        "Outer gear with internal teeth; holding it still makes the carrier the output.",
        "If it slips, the set freewheels and transmits nothing.")
    m.p("carrier", "Planet carrier", "cylinder", {"radius": 0.065, "height": 0.006}, (0, -0.016, 0), "darkMetal", (0, -1, 0), 0.12,
        "Plate holding the planet pins; it is the slow output.", "The planets have nothing to push.")
    m.p("output_shaft", "Output shaft", "cylinder", {"radius": 0.01, "height": 0.08}, (0, -0.06, 0), "metal", (0, -1, 0), 0,
        "Delivers the reduced speed and multiplied torque.", "No output.", parent="carrier")
    for i, ang in enumerate((0, 120, 240), start=1):
        x = 0.0575 * math.cos(math.radians(ang))
        z = 0.0575 * math.sin(math.radians(ang))
        m.p(f"planet_{i}", f"Planet gear {i}", "gear", {"radius": 0.0275, "thickness": 0.02, "teeth": 16, "toothDepth": 0.004},
            (round(x, 4), 0, round(z, 4)), "brass", (0, 1, 0), 0.1,
            "Meshes with both sun and ring, sharing the load with the other planets.",
            "Load shifts to the other planets and they wear quickly.")
    m.p("sun_gear", "Sun gear", "gear", {"radius": 0.03, "thickness": 0.02, "teeth": 18, "toothDepth": 0.005}, (0, 0, 0), "accent",
        (0, 1, 0), 0.2, "Central input gear that drives all three planets.", "No input power reaches the planets.")
    m.p("input_shaft", "Input shaft", "cylinder", {"radius": 0.008, "height": 0.08}, (0, 0.05, 0), "metal", (0, 1, 0), 0,
        "Turns the sun gear.", "No drive.", parent="sun_gear")
    m.step(["carrier", "output_shaft"], "Set the carrier and output shaft inside the ring.")
    m.step(["planet_1", "planet_2", "planet_3"], "Place the three planets on the carrier pins.")
    m.step(["sun_gear", "input_shaft"], "Slide the sun gear into the middle.")
    m.q("With the ring held still and the sun driving, what does the carrier do?",
        ["Stops", "Turns slower than the sun, in the same direction", "Turns faster in reverse", "Wobbles"], 1,
        "The planets roll around the fixed ring, dragging the carrier along at reduced speed.")
    m.q("Why are planetary gearsets so compact for their strength?",
        ["They use plastic", "Several planets share the load at once", "They have no teeth", "They spin slowly"], 1,
        "Three planets carry the torque together, so each gear can be smaller.")
    m.q("Where are planetary gearsets common?",
        ["Automatic transmissions and power tools", "Only in clocks", "Only in bicycles", "Nowhere"], 0,
        "Their compactness and multiple ratios suit transmissions, drills and robot joints.")
    return m


def flashlight():
    m = Model("flashlight", "LED flashlight", "How does a flashlight work?",
              "Batteries in series push current through the tail switch, along the metal body to a driver board that "
              "regulates it for the LED. A reflector and lens shape the light into a beam.")
    m.p("body_tube", "Body tube", "cylinder", {"radius": 0.018, "height": 0.14}, (0, 0, 0), "darkMetal", (0, 1, 0), 0,
        "Holds the batteries and carries the return current.", "Open circuit: no light.", ALONG_X)
    m.p("battery_1", "Battery 1", "cylinder", {"radius": 0.0085, "height": 0.05}, (-0.035, 0, 0), "copper", (0, 1, 0), 0.08,
        "1.5 V cell; in series with the second it gives about 3 V.", "Not enough voltage to light the LED.", ALONG_X)
    m.p("battery_2", "Battery 2", "cylinder", {"radius": 0.0085, "height": 0.05}, (0.018, 0, 0), "copper", (0, 1, 0), 0.13,
        "Second cell, adding its voltage to the first.", "Not enough voltage to light the LED.", ALONG_X)
    m.p("tail_cap", "Tail cap", "cylinder", {"radius": 0.019, "height": 0.02}, (-0.08, 0, 0), "darkMetal", (-1, 0, 0), 0.16,
        "Closes the tube and houses the switch.", "Batteries fall out.", ALONG_X)
    m.p("tail_spring", "Spring", "cylinder", {"radius": 0.006, "height": 0.012}, (-0.067, 0, 0), "metal", (-1, 0, 0), 0.03,
        "Presses the cells together and completes the contact.", "Flickering from loose contact.", ALONG_X, parent="tail_cap")
    m.p("tail_switch", "Switch", "cylinder", {"radius": 0.006, "height": 0.006}, (-0.093, 0, 0), "rubber", (-1, 0, 0), 0.03,
        "Opens or closes the circuit.", "Light won't turn on or off.", ALONG_X, parent="tail_cap")
    m.p("driver_board", "Driver board", "cylinder", {"radius": 0.012, "height": 0.003}, (0.072, 0, 0), "copper", (0, -1, 0), 0.06,
        "Regulates current so the LED stays bright as the batteries drain.", "The LED dims fast or burns out.", ALONG_X)
    m.p("led", "LED", "sphere", {"radius": 0.003}, (0.08, 0, 0), "accent", (0, 1, 0), 0.06,
        "Semiconductor chip that emits light when current flows.", "No light.")
    m.p("head", "Head", "cylinder", {"radius": 0.025, "height": 0.04}, (0.095, 0, 0), "darkMetal", (1, 0, 0), 0.12,
        "Holds the reflector and lens and sinks LED heat.", "LED overheats.", ALONG_X)
    m.p("reflector", "Reflector", "cone", {"radius": 0.022, "height": 0.025}, (0.095, 0, 0), "metal", (1, 0, 0), 0.03,
        "Polished cup that redirects sideways light into a beam.", "Wide, weak spill instead of a beam.", ALONG_X,
        parent="head")
    m.p("lens", "Lens", "cylinder", {"radius": 0.022, "height": 0.003}, (0.114, 0, 0), "glass", (1, 0, 0), 0.06,
        "Clear window that seals the head.", "Water and dust reach the reflector.", ALONG_X, parent="head")
    m.p("o_ring", "O-ring", "torus", {"outerRadius": 0.019, "innerRadius": 0.016}, (0.066, 0, 0), "rubber", (0, 0, 1), 0.05,
        "Rubber seal at the threads that keeps water out.", "Water gets in and corrodes contacts.", ALONG_X)
    m.step(["battery_1", "battery_2"], "Insert both batteries, positive end toward the head.")
    m.step(["tail_cap", "tail_spring", "tail_switch"], "Screw on the tail cap with its spring and switch.")
    m.step(["driver_board", "led"], "Seat the driver board and LED at the front of the tube.")
    m.step(["head", "reflector", "lens", "o_ring"], "Thread on the head with its reflector, lens and O-ring.")
    m.q("Why are the two batteries in series?",
        ["To add their voltages", "To make them last longer", "For balance", "To cool them"], 0, "Series cells add voltage.")
    m.q("What does the driver board do?",
        ["Stores charge", "Regulates the current to the LED", "Focuses the beam", "Seals the head"], 1,
        "LEDs need controlled current; the driver keeps it steady.")
    m.q("What turns the scattered LED light into a beam?",
        ["The switch", "The reflector", "The spring", "The O-ring"], 1, "Its curved, polished surface aims light forward.")
    return m


def bottle_jack():
    m = Model("bottle_jack", "Hydraulic bottle jack", "How does a hydraulic jack work?",
              "Each pump stroke pushes a little oil through one-way valves into the big cylinder. Because pressure is "
              "the same everywhere in the oil, the large ram feels a force many times bigger than your push.")
    m.p("base", "Base", "box", {"size": [0.1, 0.015, 0.08]}, (0, -0.12, 0), "darkMetal", (0, 1, 0), 0,
        "Steel base with the oil passages and valves.", "The jack tips or leaks.")
    m.p("main_cylinder", "Main cylinder", "cylinder", {"radius": 0.022, "height": 0.15}, (0, -0.035, 0), "metal", (0, 1, 0), 0,
        "Large bore that the ram slides in.", "Scored walls leak and the load drifts down.")
    m.p("ram", "Ram", "cylinder", {"radius": 0.018, "height": 0.16}, (0, 0.04, 0), "accent", (0, 1, 0), 0.18,
        "Large piston pushed up by oil pressure: big area, big force.", "Nothing lifts.")
    m.p("saddle", "Saddle", "cylinder", {"radius": 0.02, "height": 0.01}, (0, 0.125, 0), "darkMetal", (0, 1, 0), 0.04,
        "Grooved cap that contacts the load.", "The load can slip off.", parent="ram")
    m.p("pump_cylinder", "Pump cylinder", "cylinder", {"radius": 0.009, "height": 0.07}, (-0.055, -0.075, 0), "metal", (-1, 0, 0), 0.06,
        "Small bore the pump piston works in.", "Pumping does nothing.")
    m.p("pump_piston", "Pump piston", "cylinder", {"radius": 0.006, "height": 0.08}, (-0.055, -0.035, 0), "metal", (0, 1, 0), 0.12,
        "Small piston driven by the handle: small area, high pressure.", "No pressure builds.")
    m.p("check_valve_in", "Inlet check valve", "sphere", {"radius": 0.004}, (-0.04, -0.105, 0), "metal", (0, 0, 1), 0.05,
        "Lets oil from the reservoir into the pump, never back.", "Oil flows backward; the jack won't rise.")
    m.p("check_valve_out", "Outlet check valve", "sphere", {"radius": 0.004}, (-0.022, -0.105, 0), "metal", (0, 0, 1), 0.08,
        "Lets oil into the main cylinder and holds it there.", "The ram sinks between strokes.")
    m.p("release_valve", "Release valve", "cylinder", {"radius": 0.004, "height": 0.03}, (0.06, -0.105, 0), "brass", (1, 0, 0), 0.08,
        "Opened to let oil return to the reservoir and lower the load.", "The jack can't be lowered, or won't hold.", ALONG_X)
    m.p("reservoir", "Reservoir", "cylinder", {"radius": 0.035, "height": 0.16}, (0, -0.035, 0), "glass", (0, 0, -1), 0.15,
        "Outer shell holding spare oil.", "Low oil: the ram stops short.")
    m.p("handle_socket", "Handle socket", "box", {"size": [0.03, 0.012, 0.012]}, (-0.075, -0.0, 0), "darkMetal", (-1, 0, 0), 0.14,
        "Lever pivot that multiplies your hand force onto the pump piston.", "No leverage on the pump.")
    m.step(["ram", "saddle"], "Slide the ram into the main cylinder and cap it with the saddle.")
    m.step(["pump_cylinder", "pump_piston"], "Fit the pump piston in its small cylinder.")
    m.step(["check_valve_in", "check_valve_out"], "Drop in both check valve balls.")
    m.step(["release_valve"], "Thread in the release valve.")
    m.step(["reservoir", "handle_socket"], "Close it with the reservoir shell and add the handle socket.")
    m.q("Why does the ram push much harder than the pump piston?",
        ["The oil is heavier there", "Same pressure acts on a much larger area", "A spring helps", "The handle is long"], 1,
        "Force equals pressure times area (Pascal's principle).")
    m.q("What stops the load from sinking between pump strokes?",
        ["The saddle", "The outlet check valve", "The reservoir", "Friction"], 1,
        "It only lets oil flow into the cylinder, never back.")
    m.q("How do you lower the jack?",
        ["Pump faster", "Open the release valve so oil returns to the reservoir", "Remove the saddle", "Heat the oil"], 1,
        "Opening it lets oil escape the main cylinder and the load comes down.")
    return m


def ceiling_fan():
    m = Model("ceiling_fan", "Ceiling fan", "How does a ceiling fan work?",
              "An induction motor in the housing spins pitched blades. Their tilt pushes air down in summer for a "
              "cooling breeze; reversed in winter, they gently pull air up to mix warm air down from the ceiling.")
    m.p("motor_housing", "Motor housing", "cylinder", {"radius": 0.07, "height": 0.05}, (0, 0.03, 0), "brass", (0, 1, 0), 0,
        "Decorative shell around the motor that the blades attach to.", "Blades have no mount.")
    m.p("stator", "Stator", "cylinder", {"radius": 0.045, "height": 0.03}, (0, 0.03, 0), "copper", (0, 0, 1), 0.18,
        "Fixed coils that make a rotating magnetic field.", "No field, no rotation.")
    m.p("rotor", "Rotor", "torus", {"outerRadius": 0.068, "innerRadius": 0.05}, (0, 0.03, 0), "darkMetal", (0, 0, -1), 0.18,
        "Outer ring dragged around by the stator's rotating field; the blades bolt to it.", "The fan hums but doesn't spin.")
    m.p("downrod", "Downrod", "cylinder", {"radius": 0.008, "height": 0.16}, (0, 0.13, 0), "metal", (0, 1, 0), 0.06,
        "Hangs the fan at a safe, effective height.", "The fan hangs too close to the ceiling.")
    m.p("canopy", "Canopy", "cylinder", {"radius": 0.05, "height": 0.025}, (0, 0.22, 0), "brass", (0, 1, 0), 0.12,
        "Covers the ceiling mount and wiring.", "Exposed wiring at the ceiling.")
    for i, yaw in enumerate((0, 90, 180, 270), start=1):
        r = math.radians(yaw)
        d = (math.cos(r), 0, -math.sin(r))
        m.p(f"blade_{i}", f"Blade {i}", "box", {"size": [0.3, 0.004, 0.07]}, (round(0.22 * d[0], 4), 0.02, round(0.22 * d[2], 4)),
            "plastic", tuple(round(c, 4) for c in d), 0.12,
            "Tilted about 12 degrees so its spin pushes air down, or up when reversed.",
            "A warped blade wobbles the whole fan.", (12, yaw, 0))
    m.p("switch_housing", "Switch housing", "cylinder", {"radius": 0.04, "height": 0.02}, (0, -0.005, 0), "brass", (0, -1, 0), 0.08,
        "Holds the speed switch, reversing switch and capacitor.", "Speed and direction can't change.")
    m.p("light_kit", "Light kit", "sphere", {"radius": 0.035}, (0, -0.04, 0), "glass", (0, -1, 0), 0.16,
        "Glass globe with the light underneath.", "No light.")
    m.step(["stator", "rotor"], "Assemble the motor: stator inside, rotor around it.")
    m.step(["downrod", "canopy"], "Thread on the downrod and hang it from the canopy.")
    m.step(["blade_1", "blade_2", "blade_3", "blade_4"], "Bolt the four blades to the rotor.")
    m.step(["switch_housing", "light_kit"], "Fit the switch housing and light kit underneath.")
    m.q("Why are the blades tilted?",
        ["For looks", "So spinning pushes air along the axis instead of just stirring it", "To balance the fan", "To reduce noise only"], 1,
        "The pitch turns rotation into airflow, like a propeller.")
    m.q("Which way should a ceiling fan push air in summer?",
        ["Down onto people", "Up toward the ceiling", "Sideways", "It doesn't matter"], 0,
        "Moving air over skin speeds evaporation, which feels cooler.")
    m.q("Does a ceiling fan cool the room's air temperature?",
        ["Yes, by several degrees", "No, it cools people by moving air; the motor adds a little heat", "Only at night", "Only with the light on"], 1,
        "It creates wind chill on skin but doesn't lower the air temperature.")
    return m


def rocket_engine():
    m = Model("rocket_engine", "Liquid rocket engine", "How does a rocket engine work?",
              "Turbopumps force fuel and oxidizer into the combustion chamber at high pressure. They burn, and the "
              "bell nozzle expands the hot gas to very high speed; pushing that mass backward pushes the rocket forward.")
    m.p("combustion_chamber", "Combustion chamber", "cylinder", {"radius": 0.04, "height": 0.08}, (0, 0.035, 0), "copper", (0, 1, 0), 0,
        "Where propellants burn at high pressure; fuel flowing through its walls keeps it from melting.",
        "A burn-through destroys the engine.")
    m.p("injector_plate", "Injector plate", "cylinder", {"radius": 0.04, "height": 0.008}, (0, 0.08, 0), "copper", (0, 1, 0), 0.14,
        "Hundreds of holes spray and mix fuel and oxidizer for stable burning.", "Poor mixing causes instability or burn-through.")
    m.p("igniter", "Igniter", "cylinder", {"radius": 0.004, "height": 0.03}, (0, 0.1, 0), "accent", (0, 1, 0), 0.03,
        "Lights the propellants at startup.", "The engine fails to start.", parent="injector_plate")
    m.p("nozzle", "Bell nozzle", "cone", {"radius": 0.09, "height": 0.2}, (0, -0.1, 0), "darkMetal", (0, -1, 0), 0.15,
        "Narrows to a throat then flares, accelerating exhaust to supersonic speed.",
        "A damaged nozzle wastes thrust and can steer the rocket off course.")
    m.p("turbopump", "Turbopump", "gear", {"radius": 0.028, "thickness": 0.04, "teeth": 12, "toothDepth": 0.006}, (0.09, 0.06, 0),
        "accent", (1, 0, 0), 0.14, "A turbine spinning tens of thousands of RPM drives the fuel and oxidizer pumps.",
        "Chamber pressure collapses and thrust is lost.", ALONG_X)
    m.p("gas_generator", "Gas generator", "cylinder", {"radius": 0.012, "height": 0.04}, (0.09, 0.0, 0.03), "copper", (0, 0, 1), 0.12,
        "Burns a little propellant to make hot gas that spins the turbopump's turbine.", "The turbopump has no power.")
    m.p("fuel_line", "Fuel line", "cylinder", {"radius": 0.006, "height": 0.08}, (0.05, 0.085, 0.02), "metal", (0, 0, 1), 0.08,
        "Carries fuel from the pump to the injector, via the chamber walls for cooling.", "Fuel starvation; engine shutdown.", ALONG_X)
    m.p("oxidizer_line", "Oxidizer line", "cylinder", {"radius": 0.006, "height": 0.08}, (0.05, 0.085, -0.02), "metal", (0, 0, -1), 0.08,
        "Carries liquid oxygen to the injector.", "No oxidizer, no combustion.", ALONG_X)
    m.p("turbine_exhaust", "Turbine exhaust", "cylinder", {"radius": 0.008, "height": 0.08}, (0.12, -0.05, 0), "darkMetal", (1, 0, 0), 0.2,
        "Dumps the spent turbine gas overboard.", "Back pressure slows the turbopump.")
    m.p("gimbal_mount", "Gimbal mount", "box", {"size": [0.05, 0.015, 0.05]}, (0, 0.115, 0), "darkMetal", (0, 1, 0), 0.22,
        "Pivot that lets actuators swivel the engine to steer.", "The rocket can't steer.")
    m.step(["injector_plate", "igniter"], "Bolt the injector and igniter onto the chamber.")
    m.step(["nozzle"], "Attach the bell nozzle below the throat.")
    m.step(["turbopump", "gas_generator"], "Mount the turbopump and the gas generator that drives it.")
    m.step(["fuel_line", "oxidizer_line", "turbine_exhaust"], "Plumb the propellant lines and turbine exhaust.")
    m.step(["gimbal_mount"], "Top it with the gimbal mount.")
    m.q("Why does a rocket need an oxidizer tank?",
        ["To cool the fuel", "There's no air in space, so it must carry its own oxygen", "To increase weight", "To steer"], 1,
        "Combustion needs an oxidizer; rockets carry it as liquid oxygen or similar.")
    m.q("What does the bell nozzle do?",
        ["Mixes propellants", "Expands the gas so its pressure turns into very high exhaust speed", "Stores fuel", "Ignites the engine"], 1,
        "A converging-diverging nozzle accelerates the exhaust to supersonic speed.")
    m.q("What powers the turbopump in a gas-generator engine?",
        ["A battery", "Hot gas from burning a little propellant", "Air from the atmosphere", "The nozzle"], 1,
        "A small gas generator burns propellant to drive the pump turbine.")
    return m


# ---- v1.1 extras: real-world size (meters, largest dimension) and motion drivers ----
# Pivots and slide amplitudes are in the model's unscaled units; spec() applies the model scale.
def spin(pid, axis, ratio, phase=0):
    return {"partId": pid, "kind": "spin", "axis": axis, "ratio": ratio, "phaseDeg": phase}


def orbit(pid, axis, ratio, pivot):
    return {"partId": pid, "kind": "orbit", "axis": axis, "ratio": ratio, "pivot": list(pivot)}


def swing(pid, axis, ratio, deg, pivot=None, phase=0):
    d = {"partId": pid, "kind": "swing", "axis": axis, "ratio": ratio, "amplitudeDeg": deg, "phaseDeg": phase}
    if pivot is not None:
        d["pivot"] = list(pivot)
    return d


def slide(pid, axis, ratio, amp, phase=0):
    return {"partId": pid, "kind": "slide", "axis": axis, "ratio": ratio, "amplitude": amp, "phaseDeg": phase}


X, Y, Z = (1, 0, 0), (0, 1, 0), (0, 0, 1)
LEFT_BANK = (-0.7071, 0.7071, 0)
RIGHT_BANK = (0.7071, 0.7071, 0)
# Planetary set, ring fixed: carrier = sun * Zs / (Zs + Zr) with Zs 18, Zr 50; planets spin -0.827 relative to the carrier.
CARRIER = round(18 / 68, 4)

EXTRAS = {
    "golden_gate": {"label": "Move vehicle", "drivers": [slide("truck", X, .16, .35)]},
    "computer": {"real": .44, "label": "Fan", "drivers": [spin("fan", X, 1)]},
    "jet_engine": {"real": 3.5, "label": "Run engine", "drivers": [
        spin("fan", X, 1), spin("spinner", X, 1), spin("lp_compressor", X, 1), spin("lp_turbine", X, 1),
        spin("booster", X, 1), spin("rear_turbine", X, 1), spin("hp_shaft", X, 2.5), spin("rear_rotor", X, 2.5),
        spin("shaft", X, 1), spin("hp_compressor", X, 2.5), spin("hp_turbine", X, 2.5)]},
    "bicycle_hub": {"real": 0.15, "label": "Spin wheel", "drivers": [
        spin("hub_shell", X, 1), spin("flange_left", X, 1), spin("flange_right", X, 1), spin("freewheel", X, 1),
        spin("bearing_left", X, 0.5), spin("bearing_right", X, 0.5)]},
    "ballpoint_pen": {"real": 0.14, "label": "Click", "drivers": [
        slide("clicker", (0, -1, 0), 1, 0.004), slide("refill", (0, -1, 0), 1, 0.004), slide("ball", (0, -1, 0), 1, 0.004),
        spin("cam", Y, 0.25)]},
    "padlock": {"real": 0.07, "label": "Work the pins", "drivers": [
        slide("key_pin_1", Y, 1, 0.0015, 0), slide("key_pin_2", Y, 1, 0.0015, 120), slide("key_pin_3", Y, 1, 0.0015, 240),
        slide("driver_pin_1", Y, 1, 0.0015, 0), slide("driver_pin_2", Y, 1, 0.0015, 120), slide("driver_pin_3", Y, 1, 0.0015, 240),
        slide("shackle", Y, 0.5, 0.008)]},
    "v8_engine": {"real": 0.75, "label": "Run engine", "drivers": [
        spin("crankshaft", Z, 1), spin("flywheel", Z, 1),
        slide("piston_l1", LEFT_BANK, 1, 0.015, 0), slide("piston_l2", LEFT_BANK, 1, 0.015, 270),
        slide("piston_l3", LEFT_BANK, 1, 0.015, 90), slide("piston_l4", LEFT_BANK, 1, 0.015, 180),
        slide("piston_r1", RIGHT_BANK, 1, 0.015, 90), slide("piston_r2", RIGHT_BANK, 1, 0.015, 0),
        slide("piston_r3", RIGHT_BANK, 1, 0.015, 180), slide("piston_r4", RIGHT_BANK, 1, 0.015, 270)]},
    "camera_lens": {"real": 0.09, "label": "Focus", "drivers": [
        slide("middle_group", Z, 0.5, 0.006), spin("af_motor", Z, 0.5), spin("focus_ring", Z, 0.5), swing("aperture", Z, 0.5, 40)]},
    "mechanical_watch": {"real": 0.04, "label": "Wind and run", "drivers": [
        spin("mainspring_barrel", Z, 0.01), spin("center_wheel", Z, -0.12), spin("third_wheel", Z, 0.4),
        spin("fourth_wheel", Z, -1), spin("escape_wheel", Z, 7.5), swing("pallet_fork", Z, 7.5, 12),
        swing("balance_wheel", Z, 7.5, 160),
        orbit("minute_hand", (0, 0, -1), 0.12, (0, 0, 0.009)), orbit("hour_hand", (0, 0, -1), 0.01, (0, 0, 0.009))]},
    "dc_motor": {"real": 0.06, "label": "Power on", "drivers": [
        spin("armature", X, 1), spin("commutator", X, 1), spin("shaft", X, 1)]},
    "hard_drive": {"real": 0.147, "label": "Spin up", "drivers": [
        spin("platter_1", Y, 3), spin("platter_2", Y, 3), spin("spindle_motor", Y, 3),
        swing("actuator_arm", Y, 0.8, 12, (0.045, 0.005, 0.055)), swing("head", Y, 0.8, 12, (0.045, 0.005, 0.055))]},
    "spark_plug": {"real": 0.085},
    "gearbox": {"real": 0.3, "label": "Turn input", "drivers": [
        spin("input_shaft", Z, 1), spin("input_pinion", Z, 1),
        spin("intermediate_shaft", Z, -0.4), spin("intermediate_gear", Z, -0.4), spin("intermediate_pinion", Z, -0.4),
        spin("output_shaft", Z, 0.1333), spin("output_gear", Z, 0.1333)]},
    "centrifugal_pump": {"real": 0.6, "label": "Run pump", "drivers": [
        spin("impeller", Z, 2), spin("shaft", Z, 2)]},
    "computer_mouse": {"real": 0.12, "label": "Click and scroll", "drivers": [
        spin("scroll_wheel", X, 0.5), slide("switch_left", (0, -1, 0), 1, 0.0015, 0), slide("switch_right", (0, -1, 0), 1, 0.0015, 180)]},
    "smartphone": {"real": 0.15, "label": "Vibrate", "drivers": [slide("haptic_motor", X, 6, 0.002)]},
    "wind_turbine": {"real": 160, "label": "Catch the wind", "drivers": [
        spin("hub", X, 0.5), spin("main_shaft", X, 0.5), spin("generator", X, 8),
        orbit("blade_1", X, 0.5, (-0.06, 0.02, 0)), orbit("blade_2", X, 0.5, (-0.06, 0.02, 0)), orbit("blade_3", X, 0.5, (-0.06, 0.02, 0))]},
    "planetary_gearset": {"real": 0.25, "label": "Drive the sun", "drivers": [
        spin("sun_gear", Y, 1), spin("input_shaft", Y, 1), spin("carrier", Y, CARRIER), spin("output_shaft", Y, CARRIER),
        spin("planet_1", Y, -0.827), orbit("planet_1", Y, CARRIER, (0, 0, 0)),
        spin("planet_2", Y, -0.827), orbit("planet_2", Y, CARRIER, (0, 0, 0)),
        spin("planet_3", Y, -0.827), orbit("planet_3", Y, CARRIER, (0, 0, 0))]},
    "flashlight": {"real": 0.17, "label": "Click on", "drivers": [slide("tail_switch", X, 1, 0.002)]},
    "bottle_jack": {"real": 0.25, "label": "Pump handle", "drivers": [
        swing("handle_socket", Z, 1, 20, (-0.06, 0, 0)), slide("pump_piston", Y, 1, 0.02),
        slide("check_valve_in", Y, 1, 0.002, 180), slide("check_valve_out", Y, 1, 0.002, 0),
        slide("ram", Y, 0.25, 0.012), slide("saddle", Y, 0.25, 0.012)]},
    "ceiling_fan": {"real": 1.3, "label": "Turn on", "drivers": [
        spin("motor_housing", Y, 0.5), spin("rotor", Y, 0.5),
        orbit("blade_1", Y, 0.5, (0, 0, 0)), orbit("blade_2", Y, 0.5, (0, 0, 0)),
        orbit("blade_3", Y, 0.5, (0, 0, 0)), orbit("blade_4", Y, 0.5, (0, 0, 0))]},
    "rocket_engine": {"real": 3.0, "label": "Spin turbopump", "drivers": [spin("turbopump", X, 6)]},
}


MODELS = [jet_engine, *build_exhibits(Model), bicycle_hub, ballpoint_pen, padlock, v8_engine, camera_lens, mechanical_watch, dc_motor,
          hard_drive, spark_plug, gearbox, centrifugal_pump, computer_mouse, smartphone, wind_turbine,
          planetary_gearset, flashlight, bottle_jack, ceiling_fan, rocket_engine]


def check(spec):
    """Cheap pre-check; the full rules run in the Kotlin tests."""
    errs = []
    for p in spec["parts"]:
        for k in ("function", "failureEffect"):
            if len(p[k]) > 280:
                errs.append(f"{p['id']}.{k} too long ({len(p[k])})")
        if len(p["name"]) > 40:
            errs.append(f"{p['id']}.name too long")
        if any(abs(c) > 1 for c in p["position"]):
            errs.append(f"{p['id']} position out of bounds {p['position']}")
    for s in spec["steps"]:
        if len(s["caption"]) > 160:
            errs.append(f"caption too long: {s['caption'][:40]}")
    for q in spec["quiz"]:
        if any(len(o) > 100 for o in q["options"]) or len(q["question"]) > 200 or len(q["explanation"]) > 280:
            errs.append(f"quiz text too long: {q['question'][:40]}")
    if len(spec["summary"]) > 400:
        errs.append("summary too long")
    if len(spec["title"]) > 60:
        errs.append("title too long")
    if len(spec["parts"]) > 40 or len(spec["parts"]) < 4:
        errs.append("part count")
    if len(spec["steps"]) > 12:
        errs.append("step count")
    return errs


def main():
    os.makedirs(OUT, exist_ok=True)
    for f in os.listdir(OUT):
        if f.endswith(".json"):
            os.remove(os.path.join(OUT, f))
    index = []
    failed = False
    for i, build in enumerate(MODELS):
        spec = build().spec()
        errs = check(spec)
        if errs:
            failed = True
            print(f"{spec['id']}: " + "; ".join(errs))
        with open(os.path.join(OUT, f"{spec['id']}.json"), "w") as fh:
            json.dump(spec, fh, indent=1)
            fh.write("\n")
        index.append({"id": spec["id"], "title": spec["title"], "order": i})
    with open(os.path.join(OUT, "index.json"), "w") as fh:
        json.dump(index, fh, indent=1)
        fh.write("\n")
    print(f"wrote {len(index)} curated models to {os.path.relpath(OUT, ROOT)}")
    return 1 if failed else 0


if __name__ == "__main__":
    sys.exit(main())
