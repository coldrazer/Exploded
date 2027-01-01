"""The four new subjects. Each row is also a stop in the guided explanation."""


def build_exhibits(Model):
    def lessons(model, rows, questions):
        for i, (key, title, color, note, loss) in enumerate(rows):
            t = i - (len(rows) - 1) / 2
            if model.id == "song":
                size, at, vector, rotation = (.66, .06, .08), (0, -t * .067, 0), (0, -t * .124, 0), (0, 0, 0)
            else:
                size, at = (.25, .326, .008), (0, 0, t * .014)
                vector, rotation = (t * .16, t * .055, t * .026), (0, 0, -t * 5)
            distance = sum(x * x for x in vector) ** .5
            axis = [round(x / distance, 5) for x in vector] if distance else (0, 1, 0)
            model.p(key, title, "box", {"size": list(size)}, at, color, axis, distance, note, loss, rotation)
            model.step([key], note)
        for q in questions:
            model.q(*q)
        return model

    def bridge():
        m = Model("golden_gate", "Golden Gate Bridge", "How does a suspension bridge carry traffic?",
                  "Follow a vehicle load across the deck, up the suspenders and out to the towers and anchorages. Vertical dimensions and cable thickness are exaggerated.")
        def piece(key, name, size, height, color, offset, note, loss):
            distance = sum(x*x for x in offset)**.5
            axis = [round(x / distance, 5) for x in offset]
            m.p(key, name, "box", {"size": size}, [0,height,0], color, axis, distance, note, loss)
            m.step([key], note)
        piece("truck","Vehicle",[.055,.033,.03],-.005,"brass",[-.13,.067,.13],
              "A moving axle concentrates weight at small tire contact patches. The deck spreads this load into several supporting members.",
              "A heavier axle increases local deck bending.")
        piece("deck","Road deck",[.84,.012,.088],-.03,"darkMetal",[0,-.025,.16],
              "The orthotropic steel deck uses a top plate reinforced by ribs. The 1,280 m main span runs between the two towers.",
              "A flexible floor would concentrate stresses around each wheel.")
        piece("truss","Stiffening trusses",[.84,.032,.1],-.052,"copper",[0,-.095,.07],
              "Triangulated steel members stiffen the roadway. Chords carry bending as a pair of axial forces.",
              "A deck without this stiffness would deform more under uneven traffic.")
        piece("hangers","Suspender ropes",[.83,.215,.1],.084,"metal",[0,.048,.11],
              "Vertical ropes transfer deck loads to bands on the main cables. The actual bridge has 250 pairs. This drawing samples the repeating bays.",
              "Adjacent connections must redistribute load if a rope stops carrying tension.")
        piece("cables","Main cables",[.85,.24,.11],.10,"accent",[0,.147,0],
              "Two continuous main cables carry tension. Each contains 61 strands with 27,572 steel wires in total.",
              "Losing effective metallic area raises the stress carried by remaining wires.")
        piece("saddles","Tower saddles",[.59,.02,.134],.21,"brass",[0,.070,-.02],
              "Grooved steel castings turn cable tension over each tower. The cable direction changes, producing a downward force.",
              "A sharp bend would concentrate contact pressure on individual wires.")
        piece("towers","Steel towers",[.59,.36,.144],.03,"accent",[0,0,-.15],
              "The two 746 ft towers carry compressive forces down into the piers. Cross beams connect their legs.",
              "Unbraced columns are less resistant to sideways movement and buckling.")
        piece("piers","Piers and foundations",[.63,.10,.19],-.20,"plastic",[0,-.12,-.05],
              "Each tower rests on a massive concrete pier that spreads concentrated forces into the supporting ground.",
              "Differential settlement changes the alignment of the superstructure.")
        piece("anchors","Cable anchorages",[.9,.11,.16],-.073,"ceramic",[0,-.11,-.15],
              "At the ends of the suspension spans, wire strands fan out into anchor hardware embedded in concrete.",
              "Without end restraint, cable tension could pull the ends inward.")
        m.q("Which element works primarily in tension?",["Main cable","Concrete pier","Tower leg","Road paint"],0,"A cable can pull along its length.")
        m.q("What turns the cable over a tower?",["Deck rib","Saddle","Bearing seal","Floor beam"],1,"The grooved saddle supports the cable through the bend.")
        m.q("How many strands form one main cable?",["2","250","61","4,200"],2,"Each of the 61 strands contains an average of 452 wires.")
        return m

    def computer():
        m = Model("computer", "Desktop computer", "What is inside a desktop computer?",
                  "Follow a game frame from storage to memory, through the CPU and graphics card. Power and cooling keep the system running.")
        def box(key, title, size, pos, color, offset, note, loss):
            length = sum(x*x for x in offset)**.5
            axis = [round(x / length, 5) for x in offset] if length else (0, 0, 1)
            m.p(key, title, "box", {"size": size, "cornerRadius": .003}, pos, color, axis, length, note, loss)
        box("tray", "Chassis", [.38,.44,.21], [0,0,0], "darkMetal", [-.624,0,-.04], "Holds the components in alignment and supports the main board.", "Loose parts may move and stress connectors.")
        box("board", "Motherboard", [.28,.29,.014], [-.025,.034,-.077], "darkMetal", [-.201,.012,-.016], "Carries signals and power between the processor, memory, storage and expansion slots.", "A broken trace can isolate an entire device.")
        box("cpu", "Processor", [.08,.08,.06], [-.04,.096,-.04], "metal", [.102,.066,.134], "The CPU runs program instructions, updates the game world and submits drawing commands.", "No instructions execute.")
        box("memory", "Memory", [.044,.134,.044], [.051,.096,-.048], "darkMetal", [.184,.079,.105], "RAM holds the active program and data the processor needs quickly.", "With too little RAM, frequent transfers from storage cause pauses.")
        box("ssd", "Solid-state drive", [.095,.024,.012], [-.045,.034,-.064], "metal", [.175,.031,.155], "Flash memory keeps files when power is off. The game loads assets into working memory.", "If the drive fails, saved files may be unreadable.")
        box("gpu", "Graphics card", [.316,.114,.068], [-.012,-.049,.044], "darkMetal", [.204,-.04,.035], "The GPU processes many vertices and pixels in parallel to produce the next frame.", "The display may go blank or rendering may fall back to another GPU.")
        box("psu", "Power supply", [.342,.086,.18], [-.009,-.161,0], "darkMetal", [-.023,-.098,.05], "Converts incoming power to the DC voltages used inside the computer.", "Unstable power can reset the system.")
        m.p("fan", "Cooling fan", "gear", {"radius":.061,"thickness":.02,"teeth":9,"toothDepth":.005}, [.175,0,0], "darkMetal", [1.25,1,1], .251, "Draws cool air through the front grille. The roof radiator transfers heat from the CPU coolant to the air.", "The processor may slow down to limit its temperature.", (0,0,-90))
        box("cover", "Side panel", [.38,.44,.006], [0,0,.108], "glass", [.635,.012,.045], "Protects the internals and helps guide the airflow.", "Dust and accidental contact become more likely.")
        m.step(["tray","board"], "The chassis supports the motherboard and its connections.")
        m.step(["psu"], "The power supply feeds the board and graphics card.")
        m.step(["cpu","memory","ssd"], "The SSD supplies files, RAM holds them and the CPU executes instructions.")
        m.step(["gpu"], "The graphics card turns scene data into pixels.")
        m.step(["fan","cover"], "The fan and cover guide cooling air through the case.")
        m.q("What retains files without power?", ["Fan","RAM","SSD","Processor"], 2, "Flash storage is nonvolatile.")
        m.q("What draws the frame?", ["GPU","Power supply","Case","SSD"], 0, "The GPU handles the rendering work.")
        m.q("Why might a hot CPU slow down?", ["To charge RAM","To reduce heat","To expand storage","To turn on the screen"], 1, "Thermal throttling lowers heat output.")
        return m

    def song():
        return lessons(Model("song", "Afterglow", "How is a song layered?",
            "An original four-bar loop at 96 BPM. Each row is one instrument. Read the 16 steps from left to right. Play the mix and select a row to hear it alone."), [
            ("kick","Kick drum","accent","Four deep hits anchor the quarter notes. Each hit starts high and quickly drops in pitch.", "Without the kick the downbeats lose their weight."),
            ("hat","Hi-hat","ceramic","Short bursts of filtered noise fall halfway between the kicks, on the offbeats.", "The groove loses its bright offbeat pulse."),
            ("bass","Bass line","brass","Six low notes per bar follow the roots and fifths. Some land between the drum hits.", "The harmony loses its low foundation."),
            ("lead","Lead melody","glass","Five plucked notes per bar trace a melody over the bass. Listen for the change over four bars.", "The rhythm continues but the main tune disappears."),
        ], [
            ("How many beats are in this bar?",["Three","Four","Five","Six"],1,"The four kicks mark four beats."),
            ("What plays on the offbeats?",["Kick","A voice","Hi-hat","Silence"],2,"Each hat lands halfway between two beats."),
            ("What provides the low pitched notes?",["Bass","Lead","Hi-hat","Noise"],0,"The bass follows the harmony."),
        ])

    def paper():
        return lessons(Model("paper", "The space between notes", "How do you read a research paper?",
            "A miniature original study of Afterglow. Pull apart its argument and check the numbers against the song. This is a teaching example."), [
            ("question","Research question","ceramic","Does layering the four instruments of Afterglow leave any sixteenth-note slots without a new sound?", "A vague question gives the study no clear test."),
            ("hypothesis","Hypothesis","plastic","We predict that at least one slot will have no new note, even when all four tracks play.", "Without a prediction, it is easy to explain a pattern only after seeing it."),
            ("method","Method","ceramic","Divide one bar into 16 slots numbered 1 to 16. Count a slot once if any instrument starts a note there.", "Adding counts across tracks would double-count simultaneous hits."),
            ("data","Observations","plastic","Kick starts at 1, 5, 9, 13. Hat starts at 3, 7, 11, 15. Bass adds 4 and 12. The lead fills 6, 10 and 16.", "Omitting a track changes the count. Compare these positions with the song."),
            ("results","Results","ceramic","The mix has 19 starts across 13 distinct slots. Only slots 2, 8 and 14 lack a new hit. That leaves 3 of 16, or 18.75%.", "The total of 19 alone hides collisions between instruments."),
            ("limits","Conclusion and limits","plastic","The prediction holds for this pattern. Notes ring out, so a gap in note starts does not imply silence. One loop cannot represent every song.", "Calling these gaps silent would confuse a note start with its duration."),
        ], [
            ("What was counted?", ["Decibels","Lyrics","Slots with a note start","Seconds"],2,"Each occupied slot counts once."),
            ("How many slots had no start?",["Three","Six","Thirteen","Nineteen"],0,"Sixteen minus thirteen leaves three."),
            ("Does an empty slot mean silence?",["Always","No, earlier notes may sustain","Only in the bass","Only at 96 BPM"],1,"The study measured onsets, not loudness."),
        ])
    return [bridge, computer, song, paper]
