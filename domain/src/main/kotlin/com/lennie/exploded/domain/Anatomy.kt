package com.lennie.exploded.domain

/** An explanatory assembly can reuse a mechanism from another branch. The navigation path
 * belongs to the visitor, not to these immutable definitions. */
data class Element(val title: String, val glyph: String, val text: String, val children: List<Element> = emptyList())

internal fun item(title: String, glyph: String, text: String, vararg inside: Element) =
    Element(title, glyph, text, inside.toList())

object Anatomy {
    private val roots = mapOf(
        "jet_engine" to engineSections(),
        "golden_gate" to bridgeSections(),
        "computer" to computerSections(),
        "song" to musicSections(),
        "paper" to paperSections(),
    )
    fun section(model: String, part: Part): Element? =
        roots[model]?.get(part.id)?.let { Element(part.name, "", part.function, it) }
}

/** All geometry here is local to the lens. It never replaces the stored model or its progress. */
data class Detail(
    val key: String,
    val node: Element,
    val selected: Int = 0,
    val spread: Float = .92f,
    val close: Boolean = false,
    val zoom: Float = .8f,
) {
    val focus get() = node.children[selected]
    val scene: SceneSpec by lazy {
        val colors = listOf(ColorToken.COPPER, ColorToken.METAL, ColorToken.ACCENT, ColorToken.BRASS)
        val parts = node.children.mapIndexed { i, child ->
            val t = i - node.children.lastIndex * .5f
            val size = if (child.glyph == "page") .235f else .205f
            val slide = Vec3(.228f * t, .061f * t, .026f * t)
            val axis = slide.normalized().let { if (it == Vec3.ZERO) Vec3(1f, 0f, 0f) else it }
            Part(
                "p${i}_${child.glyph}", child.title, Primitive.BOX,
                PrimitiveParams(size = listOf(.16f, size, .116f)),
                listOf(0f, 0f, t * .118f), colorToken = colors[i % colors.size],
                explodeAxis = listOf(axis.x, axis.y, axis.z), explodeDistance = slide.length(),
                function = child.text, failureEffect = "",
            )
        }
        SceneSpec(
            1,
            "detail/$key",
            node.title,
            node.title,
            node.text,
            parts,
            parts.map { AssemblyStep(listOf(it.id), it.function) },
            emptyList(),
        )
    }
}

internal val joint = item(
    "Bolted joint",
    "bolt",
    "A stretched bolt holds two compressed surfaces together.",
    item("Head and washer", "ring", "A wide bearing face spreads the clamp force across the surface."),
    item("Shank", "shaft", "Elastic stretch stores the preload that keeps the joint closed."),
    item("Mating threads", "coil", "Inclined thread faces convert turning motion into axial advance."),
)

internal val bearing =
    item(
        "Rolling bearing",
        "ring",
        "Moving contacts transmit a radial force while allowing rotation.",
        item("Inner race", "ring", "The shaft turns this hardened track under the rolling elements."),
        item("Rolling elements", "balls", "Contact patches flatten slightly where load crosses each ball."),
        item("Outer race", "ring", "The stationary ring distributes the contact forces to the housing."),
    )
internal val skin = item(
    "Surface protection",
    "layers",
    "Layers separate the underlying metal from moisture and wear.",
    item("Base metal", "plate", "The substrate carries the mechanical load."),
    item("Bond layer", "grid", "A prepared interface gives the outer film a surface to grip."),
    item("Barrier film", "film", "A continuous outer layer blocks paths for moisture. A scratch opens a local path."),
)

internal fun engineSections(): Map<String, List<Element>> {
    val foil = item(
        "Blade section",
        "foil",
        "Pressure differences across a curved profile turn the air.",
        item(
            "Leading edge",
            "nose",
            "The rounded nose splits incoming flow. Incidence changes where the flow divides.",
        ),
        item("Camber", "camber", "The curved centerline guides the turn between inlet and outlet."),
        item("Trailing edge", "wake", "The two surface streams meet here and leave a thin wake."),
    )
    val root = item(
        "Blade attachment",
        "slot",
        "Root faces transfer the blade’s outward pull to the rotating disk.",
        item("Platform", "plate", "The platform forms the inner boundary of the gas passage."),
        item("Neck", "shaft", "The narrow transition carries tension from blade to root."),
        item("Root flanks", "fins", "Angled contact faces spread centrifugal loading over the disk slot."),
    )
    val rotor = item(
        "Rotor disk",
        "rotor",
        "The bore receives shaft torque. The rim distributes it to the blades.",
        item("Disk bore", "ring", "The central bore establishes the rotation axis."),
        item("Disk web", "disc", "The broad web transfers forces between bore and rim."),
        root,
    )
    val guide = item(
        "Stator cascade",
        "fins",
        "Stationary vanes set the inlet angle seen by the next rotor.",
        foil,
        item("Vane shroud", "ring", "This stationary ring locates the vane tips and limits leakage."),
        joint,
    )
    val drive = item(
        "Torque coupling",
        "shaft",
        "Interlocking shaft and disk surfaces transmit torque.",
        item("Spline teeth", "rotor", "Multiple tooth flanks share the circumferential force."),
        item("Shaft wall", "ring", "Shear in the tube wall transmits a twisting moment."),
        bearing,
    )
    val seal = item(
        "Labyrinth seal",
        "fins",
        "Repeated restrictions reduce leakage around rotating parts.",
        item("Knife edge", "ring", "A small running gap accelerates leaking gas."),
        item("Expansion cavity", "slot", "Expansion and mixing dissipate kinetic energy before the next gap."),
        item("Seal land", "film", "The opposing surface defines the gap as the rotor heats and grows."),
    )
    val cooling = item(
        "Blade cooling",
        "foil",
        "Cooler compressor bleed air removes heat from the hot blade.",
        item("Internal passage", "coil", "A winding passage increases heat exchange area."),
        item("Film holes", "grid", "Small exits spread coolant over the external surface."),
        item(
            "Thermal barrier",
            "layers",
            "A ceramic layer slows conduction to the load-bearing alloy.",
            *skin.children.toTypedArray(),
        ),
    )
    val spray = item(
        "Fuel injector",
        "shaft",
        "Small droplets expose more surface area for evaporation.",
        item("Feed bore", "ring", "The bore carries liquid into the injector."),
        item("Swirl slots", "rotor", "Tangential passages impart angular momentum to the flow."),
        item("Spray cone", "cone", "The rotating sheet breaks into droplets that mix with air."),
    )
    val flame = item(
        "Flame stabilizer",
        "rotor",
        "Recirculating hot gas continually ignites incoming mixture.",
        item("Swirler", "rotor", "Angled vanes impart swirl to incoming air."),
        item("Recirculation zone", "coil", "Slow reverse flow brings hot gas back toward fresh mixture."),
        item("Dilution holes", "grid", "Downstream air jets even out the temperature before the turbine."),
    )
    val shell = item(
        "Acoustic liner",
        "grid",
        "A perforated surface and cavities absorb selected bands of fan noise.",
        item("Face sheet", "grid", "Sound pressure drives air through small holes."),
        item("Cell core", "fins", "Trapped air acts like a spring behind the air in each opening."),
        item("Back sheet", "plate", "The solid backing closes the cavities to set their effective depth."),
    )
    val cone = item(
        "Streamlined shell",
        "cone",
        "The tapered surface changes the annular flow area smoothly.",
        item("Nose profile", "cone", "A gradual change of section limits abrupt pressure gradients."),
        item("Support ribs", "fins", "Internal ribs stiffen the thin outer wall."),
        skin,
    )
    return mapOf(
        "shaft" to listOf(drive, bearing, seal),
        "fan" to listOf(foil, root, rotor),
        "spinner" to listOf(cone, joint, drive),
        "lp_compressor" to listOf(rotor, guide, foil),
        "hp_compressor" to listOf(guide, rotor, seal),
        "combustor" to listOf(
            spray, flame,
            cooling.copy(
                title = "Liner cooling",
                text = "Bleed air cools the liner wall and forms a protective film.",
            ),
        ),
        "hp_turbine" to listOf(foil, cooling, rotor),
        "lp_turbine" to listOf(guide, rotor, drive),
        "exhaust_cone" to listOf(
            cone,
            guide.copy(
                title = "Support struts",
                text = "Streamlined members support the centerbody while straightening the exiting flow.",
            ),
            joint,
        ),
        "nacelle" to listOf(shell, skin, joint),
    )
}

internal fun bridgeSections(): Map<String, List<Element>> {
    val zinc = item(
        "Zinc coating",
        "layers",
        "Galvanizing protects the steel wire even at small surface defects.",
        item("Outer zinc", "ring", "An intact metallic barrier separates steel from water and oxygen."),
        item("Sacrificial action", "scratch", "At a wet scratch zinc can oxidize preferentially to the exposed steel."),
        item(
            "Steel interface",
            "plate",
            "Contact with the steel allows protective current to flow through the metals.",
        ),
    )
    val wire =
        item(
            "Galvanized wire",
            "shaft",
            "Each main cable contains 27,572 parallel steel wires. One wire is about 4.88 mm across.",
            item(
                "Steel core",
                "disc",
                "Drawn carbon steel carries longitudinal tension through the wire cross section.",
            ),
            zinc,
            item("Contact surface", "ring", "Neighboring wires press against one another as the strand is compacted."),
        )
    val strand =
        item(
            "Parallel strand",
            "bundle",
            "A main cable has 61 strands averaging 452 wires each. Each dot here represents one strand.",
            wire,
            item(
                "Parallel lay",
                "bundle",
                "Wire paths run along the cable. This differs from the helical lay in a rope.",
            ),
            item(
                "Compacted section",
                "disc",
                "Packing wires close together reduces the voids and forms a dense section.",
            ),
        )
    val wrap = item(
        "Cable wrapping",
        "coil",
        "Outer wire wraps and a protective coating limit water entry.",
        item("Wrap turns", "coil", "Closely spaced turns encircle the compacted bundle."),
        skin,
        item("Seam", "slot", "Gaps in the outer barrier can admit water along the wires."),
    )
    val band =
        item(
            "Cable band",
            "ring",
            "Clamp pressure develops friction so the suspender connection stays in place.",
            item("Split casting", "ring", "Two curved halves surround the main cable."),
            joint,
            item("Rope groove", "slot", "The groove seats a suspender rope and distributes its bearing pressure."),
        )
    val rope = item(
        "Wire rope",
        "coil",
        "A flexible rope carries a vertical pull to a band on the main cable.",
        item("Helical strands", "coil", "Twisting small strands gives the rope flexibility around a seat."),
        wire.copy(
            text = "Steel filaments share the pull. The suspender ropes are distinct from the parallel main cables.",
        ),
        item("Rope core", "shaft", "The central element supports the arrangement of the outer strands."),
    )
    val steel = item(
        "Steel plate",
        "plate",
        "Plates distribute axial force or bend between stiffeners.",
        item("Loaded face", "film", "Force enters through bearing or a connection."),
        item(
            "Plate thickness",
            "layers",
            "Through-thickness material separates the faces and increases bending stiffness.",
        ),
        skin,
    )
    val beam = item(
        "Built-up member",
        "fins",
        "Plates work together as a deep beam.",
        item("Top flange", "plate", "Under positive bending the upper flange is compressed."),
        item("Web", "grid", "The web joins the flanges and carries shear."),
        item("Bottom flange", "plate", "Under positive bending the lower flange stretches."),
        joint,
    )
    val pier = item(
        "Concrete mass",
        "grid",
        "A broad cross section spreads compressive force.",
        item("Aggregate", "balls", "Hard mineral particles provide much of the concrete volume."),
        item("Cement paste", "plate", "Hydrated binder joins the aggregate particles."),
        item("Interface", "film", "Local contact between paste and aggregate transfers stress."),
    )
    val bearingPlate =
        item(
            "Bearing plate",
            "layers",
            "A broad plate spreads concentrated steel contact into its support.",
            steel,
            joint,
            item("Contact patch", "grid", "A larger contact area reduces average pressure for the same force."),
        )
    val wheel = item(
        "Wheel assembly",
        "disc",
        "The wheel transmits an axle load through the tire footprint.",
        item("Tread", "ring", "Rubber deforms against the pavement to form a contact patch."),
        item("Rim", "disc", "The rim supports the tire beads."),
        bearing,
    )
    return mapOf(
        "truck" to listOf(wheel, beam.copy(title = "Chassis rail"), joint),
        "deck" to listOf(steel.copy(title = "Deck plate"), beam.copy(title = "Floor beam"), joint),
        "truss" to listOf(beam.copy(title = "Chord"), steel.copy(title = "Gusset plate"), joint),
        "hangers" to listOf(rope, band, bearingPlate.copy(title = "Lower connection")),
        "cables" to listOf(strand, wrap, band),
        "saddles" to listOf(strand, steel.copy(title = "Groove wall"), bearingPlate),
        "towers" to listOf(steel.copy(title = "Leg wall"), beam.copy(title = "Cross beam"), bearingPlate),
        "piers" to listOf(
            bearingPlate, pier,
            pier.copy(
                title = "Footing",
                text = "The footing spreads the pier reaction over a larger foundation area.",
            ),
        ),
        "anchors" to listOf(strand.copy(title = "Splayed strand"), bearingPlate.copy(title = "Anchor plate"), pier),
    )
}
