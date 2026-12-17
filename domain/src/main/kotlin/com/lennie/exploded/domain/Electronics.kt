package com.lennie.exploded.domain

private fun Piece.board() {
    iron.slab(0, 0, -12, 210, 142, 12)
    repeat(21) { i ->
        val y = i * 5 - 50
        gold.slab(-64, y, -5, 65, 1, 2)
        copper.slab(-20, y + 5, -5, 26, 1, 2, .4f)
        gold.slab(44, y + 10, -5, 106, 1, 2)
    }
    for (x in listOf(-95, 95)) for (y in listOf(-62, 62)) {
        steel.pipe(v(x, y, -19), v(x, y, -3), 6, 3, 12)
    }
}
private fun Piece.chip(x: Int, y: Int, w: Int, h: Int) {
    black.slab(x, y, 1, w, h, 10)
    for (sign in listOf(-1, 1)) repeat(12) {
        val pos = y + h * (it - 5.5f) / 13
        steel.slab(x + sign * w / 2, pos, 0, 9, 2, 5)
    }
    for (i in -2..2) for (j in -2..2) {
        val m = if ((i + j) % 3 == 0) copper else iron
        m.slab(x + i * w * .165f, y + j * h * .166f, 7, w * .15, h * .15, 2)
    }
}
private fun Piece.socket() {
    black.slab(0, -50, 4, 158, 24, 20)
    for (y in listOf(-61, -39)) steel.slab(0, y, 17, 168, 4, 8)
    repeat(32) { gold.slab(it * 4.8 - 75, -50, 15, 2, 13, 3) }
    white.slab(36, -50, 17, 5, 17, 7)
}
private fun Piece.sink() {
    copper.slab(0, 0, 13, 158, 104, 8)
    repeat(24) { steel.slab(it * 6.5 - 75, 0, 41, 2, 99, 48) }
    for (y in listOf(-41, 41)) copper.pipe(v(-84, y, 37), v(84, y, 37), 5, n = 12)
}
internal fun DetailMeshes.electronics() {
    direction = up
    spacing = 104f
    trace(
        "The light traces a signal between the highlighted circuit regions.",
        v(-90, 0, 12),
        v(0, 0, 12),
        v(90, 0, 12),
    )
    when (kind) {
        "Switching device", "PMOS pull-up", "NMOS pull-down", "MOS transistor", "Access transistor", "Cell channel" -> {
            direction = up * -1f
            spacing = 62f
            piece(0) {
                gold.slab(0, 27, 0, 76, 28, 86)
                steel.slab(0, 53, 0, 28, 24, 52)
                steel.slab(0, 67, 0, 63, 5, 80)
            }
            piece(1) {
                white.slab(0, 9, 0, 80, 8, 86)
                repeat(10) { copper.slab(it * 8 - 36, 9, 44, 2, 6, 1) }
            }
            piece(2) {
                iron.slab(0, -31, 0, 190, 52, 85)
                copper.slab(0, 0, 0, 80, 10, 85)
                for (s in listOf(-1, 1)) {
                    black.slab(s * 67.5, -5, 0, 55, 20, 86)
                    steel.slab(s * 67, 18, 0, 25, 26, 58)
                    gold.slab(s * 67, 34, 0, 47, 6, 72)
                    repeat(5) { j -> repeat(2) { k -> gold.slab(s * (46 + j * 10), k * 9 - 10, 44, 3, 3, 2) } }
                }
            }
            route = listOf(v(-68, 34, 46), v(-68, 0, 46), v(68, 0, 46), v(68, 34, 46))
            note = if (kind == "PMOS pull-up") {
                "A low gate turns the PMOS on. Watch conduction across the channel."
            } else {
                "A gate field opens a path between the two contacts. Current stops when it switches off."
            }
        }
        "computer_cpu", "computer_gpu", "Heat path" -> {
            direction = axial
            spacing = 148f
            if (kind == "Heat path") {
                piece(0) { white.slab(0, 0, -5, 120, 93, 4) }
                piece(1) { steel.slab(0, 0, 3, 156, 102, 12) }
            } else {
                piece(0) {
                    board()
                    chip(-33, 0, 88, 92)
                    repeat(16) { i -> repeat(10) { j -> gold.slab(12 * i - 90, j * 12 - 54, -21, 6, 6, 6) } }
                    offset = v(0, 0, -118)
                }
                piece(1) {
                    repeat(3) { chip(54, it * 32 - 32, 43, 28) }
                    offset = v(0, 113, 0)
                }
            }
            piece(2) { sink() }
            trace(
                "Follow heat from the active silicon into the spreader and out through the fins.",
                v(-58, 0, -15),
                v(51, 0, 8),
                v(0, 0, 20),
                v(0, 0, 83),
            )
        }
        "computer_fan", "Impeller", "Brushless motor" -> {
            direction = axial
            spacing = 180f
            route = emptyList()
            when (kind) {
                "computer_fan" -> {
                    piece(0) {
                        steel.blades(9, 32, 92, 0)
                        black.rim(33, 29, -17, 20)
                        iron.rim(33, 0, 20, 25)
                        bolts(5, 19, 25)
                        spin = 1f
                        offset = v(0, 0, 196)
                    }
                    piece(1) {
                        repeat(8) { i ->
                            val p = polar(19, i * TURN / 8)
                            copper.pipe(p - axial * 16f, p + axial * 15f, 7, 4, 14)
                        }
                        iron.rim(94, 93, -18, 18)
                        black.rim(99, 94, -20, 20)
                    }
                    piece(2) {
                        gold.rim(11, 6, -17, 17)
                        steel.rim(6, 0, -20, 20)
                        offset = v(0, 0, -196)
                    }
                }
                "Impeller" -> {
                    piece(0) {
                        black.rim(34, 8, -20, 20)
                        bolts(6, 23, 20)
                        spin = 1f
                    }
                    piece(1) {
                        steel.blades(9, 34, 91, 0)
                        spin = 1f
                    }
                    piece(2) { iron.rim(101, 94, -22, 22) }
                }
                else -> {
                    piece(0) {
                        repeat(12) { i ->
                            val p = polar(45, i * TURN / 12)
                            copper.pipe(p - axial * 19f, p + axial * 19f, 11, 6, 16)
                            steel.pipe(p - axial * 21f, p + axial * 21f, 6, n = 10)
                        }
                    }
                    piece(1) {
                        iron.rim(71, 60, -20, 20)
                        bolts(12, 66, 20, 2)
                        spin = 1f
                    }
                    piece(2) {
                        black.slab(0, 0, -28, 80, 55, 12)
                        gold.slab(0, 0, -35, 55, 32, 3)
                        offset = v(0, 0, -170)
                    }
                    pieces[0].offset = Vec3.ZERO
                    pieces[1].offset = v(0, 0, 170)
                }
            }
            note = "The field pulls the rotor around the axis. The stator and fan frame stay fixed."
        }
        "computer_board", "computer_memory", "computer_ssd", "computer_psu" -> {
            direction = axial
            val boardIndex = when (kind) {
                "computer_board" -> 0
                "computer_ssd" -> -1
                else -> 1
            }
            val socketIndex = if (kind == "computer_board") 1 else 2
            if (boardIndex >= 0) {
                piece(boardIndex) {
                    board()
                    offset = v(0, 0, -143)
                }
            }
            piece(socketIndex) {
                socket()
                offset = v(0, -76, 0)
            }
            if (kind == "computer_ssd") {
                piece(0) {
                    board()
                    chip(-46, 13, 70, 63)
                    offset = v(0, 0, -115)
                }
                piece(1) {
                    chip(46, 13, 62, 56)
                    offset = v(0, 0, 115)
                }
            } else {
                piece(if (boardIndex == 0) 2 else 0) {
                    if (kind == "computer_memory") {
                        repeat(4) { chip(it * 46 - 69, 13, 35, 72) }
                    } else {
                        chip(-56, 13, 47, 60)
                        copper.pipe(v(0, 13, -4), v(0, 13, 30), 23, 12)
                        for (y in listOf(-4, 31)) steel.pipe(v(62, y, -4), v(62, y, 39), 16)
                    }
                    offset = v(0, 0, 123)
                }
            }
            trace(
                "Track the electrical connection from the board through the contact bank.",
                v(-91, 16, -4),
                v(50, 18, 9),
                v(41, -50, 20),
            )
        }
        "Copper trace" -> {
            direction = axial * -1f
            piece(0) {
                repeat(9) {
                    val y = it * 12 - 48
                    copper.slab(-62, y, 11, 78, 4, 4)
                    gold.slab(0, y + 7, 11, 50, 4, 4, .3f)
                    copper.slab(62, y + 14, 11, 78, 4, 4)
                }
            }
            piece(1) { glass.slab(0, 0, 0, 210, 142, 18) }
            piece(2) { copper.slab(0, 0, -11, 210, 142, 4) }
            trace(
                "Current follows the trace. The reference plane provides the return path.",
                v(-102, 0, 15),
                v(0, 7, 15),
                v(102, 14, 15),
                v(102, 14, -17),
                v(-102, 0, -17),
            )
        }
        "Connector", "I/O opening" -> {
            direction = axial
            piece(0) {
                black.slab(0, 0, -17, 193, 82, 10)
                for (s in listOf(-1, 1)) iron.slab(0, s * 35, 1, 193, 12, 28)
                white.slab(-28, 0, 0, 6, 60, 24)
            }
            piece(1) {
                repeat(20) { i ->
                    if (i != 6) {
                        val x = i * 9 - 85
                        gold.pipe(v(x, -20, -12), v(x, 10, 11), 2, n = 8)
                        gold.pipe(v(x, 10, 11), v(x, 24, 7), 2, n = 8)
                    }
                }
            }
            piece(2) { repeat(20) { i -> if (i != 6) steel.slab(i * 9 - 85, 10, 14, 5, 27, 2) } }
        }
        "computer_tray", "Sheet metal", "computer_cover" -> {
            direction = axial
            piece(0) {
                iron.slab(0, 0, -5, 179, 160, 10)
                repeat(12) { black.slab(45, it * 8 - 44, 1, 50, 4, 2) }
            }
            piece(
                1,
            ) {
                if (kind == "Sheet metal") {
                    for (s in listOf(
                        -1,
                        1,
                    ))steel.slab(s * 87, 0, 14, 5, 160, 28)
                } else {
                    bolts(8, 73, 0)
                }
            }
            piece(2) {
                if (kind == "computer_tray") {
                    socket()
                } else {
                    glass.slab(0, 0, 7, 169, 148, 3)
                }
            }
            trace("Follow the bonded surface around the chassis edge.", v(-90, -80, 3), v(-90, 80, 3), v(90, 80, 3))
        }
        "Power converter", "DRAM cell", "NAND flash" -> {
            direction = across
            spacing = 58f
            piece(0) {
                chip(-74, 0, 55, 69)
                gold.slab(-37, 0, 0, 22, 5, 3)
            }
            piece(1) {
                if (kind == "Power converter") {
                    copper.wind(29, -36, 36, 11, 3)
                    iron.rim(25, 6, -41, 41)
                } else {
                    for (z in -4..4) {
                        (if (z % 2 == 0) steel else copper).slab(0, 0, z * 8, 63, 66, 7)
                    }
                }
            }
            piece(2) {
                gold.slab(37, 0, 0, 22, 5, 3)
                if (kind == "Power converter") {
                    steel.pipe(v(76, 0, -39), v(76, 0, 39), 32)
                    black.pipe(v(76, 0, 39), v(76, 0, 42), 29)
                    white.slab(76, 0, 43, 42, 2, 2)
                    white.slab(76, 0, 43, 2, 42, 2)
                } else {
                    chip(74, 0, 55, 69)
                }
            }
            trace(
                "Watch the active device control charge storage and release.",
                v(-76, 0, 11),
                v(0, 0, 44),
                v(76, 0, 45),
            )
        }
        "Logic gate" -> {
            direction = up * -1f
            spacing = 74f
            repeat(2) { i ->
                piece(i) {
                    val y = 30 - 60 * i
                    iron.slab(-18, y, -6, 131, 60, 12)
                    val diffusion = if (i == 0) copper else steel
                    diffusion.slab(-22, y, 2, 91, 34, 4)
                    white.slab(-22, y, 5, 18, 48, 2)
                    gold.slab(-22, y, 10, 12, 48, 8)
                    copper.slab(-56, y, 11, 70, 6, 4)
                    for (x in listOf(-58, 13))steel.pipe(v(x, y + 9, 4), v(x, y + 9, 15), 5, n = 10)
                }
            }
            piece(2) {
                gold.slab(32, 0, 19, 9, 83, 8)
                for (y in listOf(-21, 39))gold.slab(22, y, 19, 22, 8, 8)
                steel.slab(62, 0, 19, 56, 12, 8)
                offset = v(0, 0, 105)
            }
            trace(
                "Either the upper or lower channel drives the output. Both gates share the input.",
                v(-65, 30, 25),
                v(32, 30, 25),
                v(32, 0, 25),
                v(90, 0, 25),
            )
        }
        "Instruction decoder", "Register file", "Tag comparator", "Cache", "Binary adder",
        "Execution core", "Shader core", "Controller core",
        -> {
            direction = across
            spacing = 58f
            repeat(pieces.size) { i ->
                piece(i) {
                    val x = (i * 2 - pieces.lastIndex) * 42
                    iron.slab(x, 0, -8, 84, 124, 12)
                    black.slab(x, 0, 0, 80, 118, 4)
                    // A memory bank, gate array and routing channel share the same bus pitch.
                    val grid = when (kind) {
                        "Register file", "Cache" -> 10
                        "Instruction decoder", "Tag comparator" -> 8
                        "Binary adder" -> 4 + i
                        else -> 5 + i
                    }
                    val pitch = 70f / grid
                    repeat(grid) { col ->
                        val u = x + (col - grid * .5f + .5f) * pitch
                        copper.slab(u, 4, 3, 1, 90, 2)
                        repeat(grid) { row ->
                            val y = (row - grid * .5f + .5f) * pitch + 5
                            val layer = if ((row + col + i) % 4 == 0) gold else steel
                            layer.slab(u, y, 6, pitch * .74f, pitch * .58f, 4)
                            iron.slab(u, y, 9, pitch * .48f, pitch * .3f, 2)
                        }
                    }
                    repeat(5) { j -> gold.slab(x, j * 4 - 57, 3, 84, 1.8, 2) }
                    for (s in listOf(-1, 1))white.slab(x + s * 32, 50, 4, 4, 8, 4)
                }
            }
            val half = (pieces.size - 1) * 42
            note = when (kind) {
                "Binary adder" -> "Follow a bit through the logic to the sum and carry paths."
                "Cache" -> "An index selects a set. A matching tag allows its data line to be read."
                "Register file" -> "The selected row supplies stored bits to the read lines."
                else -> "Follow an operand across the logic blocks and shared routing lines."
            }
            route = listOf(v(-half, 30, 14), v(-half, -47, 14), v(half, -47, 14), v(half, 34, 14))
        }
        else -> error("Missing electronic assembly $kind")
    }
}
