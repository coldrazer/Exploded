"""The four new subjects. Each row is also a stop in the guided explanation."""


def build_exhibits(Model):
    def lessons(model, rows, questions):
        for i, (key, title, color, note, loss) in enumerate(rows):
            t = i - (len(rows) - 1) / 2
            if model.id == "language_model":
                size, at, vector, rotation = (.042, .24, .22), (t * .047, 0, 0), (t * .125, t * .055, 0), (0, 0, 0)
            elif model.id == "song":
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

    def language_model():
        return lessons(Model("language_model", "Inside a language model", "How does an LLM predict a token?",
            "Follow a toy example from words to scores. Each slice represents a stage of a decoder transformer. The numbers are illustrative."), [
            ("tokens", "Tokenization", "accent", "The prompt “The cat sat on the” becomes a sequence of token IDs. A token can be a word or just part of one.", "Using a different vocabulary changes the meaning of each ID."),
            ("embedding", "Embedding", "brass", "Each ID looks up a row of learned numbers. This vector is the starting representation of a token.", "Without a learned mapping the ID alone carries little useful structure."),
            ("position", "Position", "ceramic", "Order matters. A position signal helps distinguish “cat sat” from “sat cat”. Some models rotate attention queries and keys.", "The model loses an important cue about word order."),
            ("attention", "Causal attention", "glass", "Each position weighs earlier tokens and itself. The last “the” can draw on “cat” and “sat” but cannot see the next token.", "Removing the causal mask leaks future answers during training."),
            ("network", "Feed-forward network", "copper", "A small network transforms each position. Attention and feed-forward blocks repeat, with residual paths carrying information forward.", "The block loses a nonlinear way to combine features."),
            ("output", "Next-token scores", "accent", "A projection scores the vocabulary. Softmax turns scores into probabilities. A decoder might pick “mat”, append it and repeat.", "With no output projection the hidden vector has no score for each candidate."),
        ], [
            ("What does tokenization produce?", ["A picture", "A list of IDs", "New weights", "A citation"], 1, "A tokenizer maps text pieces to vocabulary IDs."),
            ("Which tokens can causal attention read?", ["Only the future", "All future tokens", "Earlier tokens and itself", "None"], 2, "The mask blocks later positions."),
            ("What follows choosing “mat”?", ["Append it and predict again", "Erase the prompt", "Retrain the model", "Discard the vocabulary"], 0, "Generation reuses the expanded context."),
        ])

    def computer():
        m = Model("computer", "Desktop computer", "What is inside a desktop computer?",
                  "Follow a game frame from storage to memory, through the CPU and graphics card. Power and cooling keep the system running.")
        def box(key, title, size, pos, color, offset, note, loss):
            length = sum(x*x for x in offset)**.5
            axis = [round(x / length, 5) for x in offset] if length else (0, 0, 1)
            m.p(key, title, "box", {"size": size, "cornerRadius": .003}, pos, color, axis, length, note, loss)
        box("tray", "Chassis", [.38,.44,.025], [0,0,-.105], "darkMetal", [-.44,0,-.08], "Holds the components in alignment and supports the main board.", "Loose parts may move and stress connectors.")
        box("board", "Motherboard", [.31,.30,.014], [0,.04,-.077], "glass", [-.15,0,-.05], "Carries signals and power between the processor, memory, storage and expansion slots.", "A broken trace can isolate an entire device.")
        box("cpu", "Processor", [.085,.085,.014], [-.04,.11,-.063], "metal", [.045,.125,.13], "The CPU runs program instructions, updates the game world and submits drawing commands.", "No instructions execute.")
        box("memory", "Memory", [.044,.15,.035], [.085,.096,-.05], "brass", [.155,.13,.05], "RAM holds the active program and data the processor needs quickly.", "With too little RAM, frequent transfers from storage cause pauses.")
        box("ssd", "Solid-state drive", [.095,.028,.01], [-.045,.028,-.063], "copper", [.19,.015,.19], "Flash memory keeps files when power is off. The game loads assets into working memory.", "If the drive fails, saved files may be unreadable.")
        box("gpu", "Graphics card", [.266,.077,.13], [0,-.047,0], "darkMetal", [.18,-.10,.06], "The GPU processes many vertices and pixels in parallel to produce the next frame.", "The display may go blank or rendering may fall back to another GPU.")
        box("psu", "Power supply", [.22,.083,.15], [0,-.156,-.005], "metal", [.025,-.14,.05], "Converts incoming power to the DC voltages used inside the computer.", "Unstable power can reset the system.")
        m.p("fan", "Cooling fan", "gear", {"radius":.064,"thickness":.02,"teeth":9,"toothDepth":.035}, [-.04,.11,.012], "accent", [1,0,1], .29, "Moves air across the processor heat sink to carry heat away.", "The processor may slow down to limit its temperature.", (90,0,0))
        box("cover", "Side panel", [.38,.44,.012], [0,0,.093], "glass", [.49,.02,.14], "Protects the internals and helps guide the airflow.", "Dust and accidental contact become more likely.")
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
    return [language_model, computer, song, paper]
