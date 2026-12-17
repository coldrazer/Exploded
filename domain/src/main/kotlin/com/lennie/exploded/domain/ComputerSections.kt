package com.lennie.exploded.domain

internal fun computerSections(): Map<String, List<Element>> {
    val transistor =
        item(
            "MOS transistor",
            "chip",
            "Gate voltage controls whether a conducting channel connects source and drain.",
            item("Gate electrode", "electrode", "The gate creates an electric field across a thin dielectric."),
            item(
                "Gate dielectric",
                "oxide",
                "The insulating layer couples the field into the channel while limiting current into the gate.",
            ),
            item("Channel", "channel", "Mobile charge carriers provide a path between source and drain."),
        )
    val gate = item(
        "Logic gate",
        "grid",
        "In a CMOS inverter one transistor pulls up while another pulls down.",
        transistor.copy(
            title = "PMOS pull-up",
            text = "A low input turns on the path to the positive supply.",
        ),
        transistor.copy(
            title = "NMOS pull-down",
            text = "A high input turns on the path to ground.",
        ),
        item("Output node", "wave", "The next gate reads the resulting voltage as the opposite logic state."),
    )
    val adder = item(
        "Binary adder",
        "chip",
        "An adder combines operand bits and a carry from the preceding position.",
        gate,
        item("Sum path", "wave", "The sum bit is one for an odd number of high inputs."),
        item("Carry path", "wave", "Two or three high inputs produce a carry into the next bit."),
    )
    val cache = item(
        "Cache",
        "grid",
        "A small local store holds recently used blocks to avoid slower memory access.",
        item("Index", "slot", "Part of the address selects a candidate set of lines."),
        item("Tag comparator", "chip", "A tag match and valid bit identify a hit.", gate, transistor),
        item("Data line", "grid", "The matching line supplies a block of nearby bytes."),
    )
    val core = item(
        "Execution core",
        "chip",
        "Instructions are decoded, scheduled and executed by hardware units.",
        item("Instruction decoder", "grid", "Encoded operations become internal control signals.", gate, transistor),
        adder,
        item("Register file", "grid", "Small fast storage supplies operands and receives results.", gate, transistor),
    )
    val trace =
        item(
            "Copper trace",
            "board",
            "A signal travels with an electromagnetic field between a trace and its reference.",
            item("Signal conductor", "coil", "A narrow copper route connects pins or pads."),
            item("Dielectric", "layers", "Insulator thickness and permittivity influence line impedance."),
            item("Return plane", "plate", "A nearby continuous plane provides a short return path."),
        )
    val socket = item(
        "Connector",
        "slot",
        "A mechanical interface aligns conductors and holds them together.",
        item("Key", "slot", "The offset notch constrains insertion orientation."),
        item("Contact spring", "coil", "Elastic deflection maintains force on a mating pad."),
        item("Plating", "film", "The surface finish limits oxidation at the contact."),
    )
    val rail =
        item(
            "Power converter",
            "coil",
            "A switching stage and energy storage regulate the voltage seen by logic.",
            transistor.copy(title = "Switching device"),
            item("Inductor", "coil", "Current through the winding stores magnetic energy and resists rapid changes."),
            item("Capacitor", "layers", "Two conductors separated by a dielectric supply transient charge."),
        )
    val heat = item(
        "Heat path",
        "fins",
        "Heat travels from the hot surface through a spreader and into moving air.",
        item("Interface layer", "film", "A thin compound fills microscopic gaps between surfaces."),
        item("Spreader", "plate", "Heat conducts sideways before reaching the larger sink."),
        item("Fins", "fins", "Closely spaced surfaces expose more area to convection."),
    )
    val frame = item(
        "Sheet metal",
        "plate",
        "A folded sheet gains stiffness without a solid block of material.",
        item("Panel face", "plate", "The broad face closes the chassis."),
        item("Folded edge", "slot", "A return flange increases resistance to bending."),
        skin,
    )
    val dram = item(
        "DRAM cell",
        "chip",
        "A small charge represents a bit and must periodically be refreshed.",
        transistor.copy(title = "Access transistor"),
        item("Storage capacitor", "layers", "The stored charge leaks away over time."),
        item("Sense amplifier", "wave", "An amplifier resolves a small voltage change and restores the read value."),
    )
    val nand = item(
        "NAND flash",
        "grid",
        "Charge stored in a cell shifts the voltage required for conduction.",
        transistor.copy(title = "Cell channel"),
        item("Charge trap", "layers", "An insulating region retains stored electrons without external power."),
        item(
            "Read threshold",
            "wave",
            "A sense circuit compares conduction at several gate voltages to distinguish states.",
        ),
    )
    val fan = item(
        "Impeller",
        "rotor",
        "An angled blade changes air momentum and produces a pressure difference.",
        item("Hub", "disc", "The motor turns this central support."),
        item("Blade pitch", "foil", "The local blade angle sets the direction of the force on the air."),
        item("Tip gap", "ring", "Air leaking around the tips reduces the pressure rise."),
    )
    val motor = item(
        "Brushless motor",
        "coil",
        "A controller switches coil current to pull the magnetic rotor around.",
        item("Stator winding", "coil", "Current in copper turns creates a magnetic field."),
        item("Magnet ring", "ring", "Permanent magnets rotate with the impeller."),
        transistor,
    )
    return mapOf(
        "tray" to listOf(
            frame, joint,
            socket.copy(
                title = "I/O opening",
                text = "A keyed opening locates the connector at the chassis wall.",
            ),
        ),
        "board" to listOf(trace, socket, rail),
        "cpu" to listOf(core, cache, heat),
        "memory" to listOf(dram, trace, socket),
        "ssd" to listOf(nand, core.copy(title = "Controller core"), socket),
        "gpu" to listOf(core.copy(title = "Shader core"), cache, heat),
        "psu" to listOf(rail, trace, socket),
        "fan" to listOf(fan, motor, bearing),
        "cover" to listOf(frame, joint, skin),
    )
}
