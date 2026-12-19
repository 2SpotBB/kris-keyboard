package com.kris.keyboard.layout

object Layouts {

    private const val NBSP = "\u00A0"

    /** Label of the comma key that shows a smiley; emoji opens from it in milestone 4. */
    const val EMOJI_COMMA = "emoji,"

    /** Label of the English emoji key (a yellow smiley; tap opens emoji). */
    const val EMOJI = "emoji"

    /** Letter key that types [c]. */
    private fun k(c: String, hint: String? = null) =
        KeySpec(c, KeyAction.Text(c), hint = hint, longPress = listOfNotNull(hint))

    /** Combining Thai mark: shown after a no-break space, commits the bare mark. */
    private fun m(c: String) = KeySpec(NBSP + c, KeyAction.Text(c))

    private fun fn(label: String, action: KeyAction, width: Float = 1f, style: KeyStyle = KeyStyle.Function) =
        KeySpec(label, action, width = width, style = style)

    /** Empty, untappable cell; a label is drawn centred and may spill into neighbouring blanks. */
    private fun blank(label: String = "") = KeySpec(label, KeyAction.None, style = KeyStyle.Blank)
    private val shift = fn("Shift", KeyAction.Shift)
    private val delete = fn("Delete", KeyAction.Delete)

    private fun letterBottomRow(spaceLabel: String) = listOf(
        fn("?123", KeyAction.ToSymbols, 1.75f, KeyStyle.Pill),
        KeySpec(EMOJI_COMMA, KeyAction.Text(","), style = KeyStyle.Function, holdAction = KeyAction.Emoji),
        fn("Globe", KeyAction.SwitchLanguage),
        KeySpec(spaceLabel, KeyAction.Space, width = 4.9f),
        fn(".", KeyAction.Text(".")),
        fn("Enter", KeyAction.Enter, 1.75f, KeyStyle.Enter),
    )

    /** English: the smiley only opens emoji; comma has its own key beside the full stop. */
    private fun englishBottomRow() = listOf(
        fn("?123", KeyAction.ToSymbols, 1.75f, KeyStyle.Pill),
        KeySpec(EMOJI, KeyAction.Emoji, style = KeyStyle.Function),
        fn("Globe", KeyAction.SwitchLanguage),
        KeySpec("English", KeyAction.Space, width = 3.9f),
        fn(",", KeyAction.Text(",")),
        fn(".", KeyAction.Text(".")),
        fn("Enter", KeyAction.Enter, 1.75f, KeyStyle.Enter),
    )

    private fun symbolBottomRow() = listOf(
        fn("ABC", KeyAction.ToLetters, 1.75f, KeyStyle.Pill),
        KeySpec(EMOJI_COMMA, KeyAction.Text(","), style = KeyStyle.Function, holdAction = KeyAction.Emoji),
        fn("Globe", KeyAction.SwitchLanguage),
        KeySpec("space", KeyAction.Space, width = 4.9f),
        fn(".", KeyAction.Text(".")),
        fn("Enter", KeyAction.Enter, 1.75f, KeyStyle.Enter),
    )

    private val th = KeyboardLayout(
        LayoutId.TH,
        listOf(
            listOf(blank(), blank("KKB v1"), blank(), k("ภ", "4"), k("ถ", "5"), m("ุ"), m("ึ"),
                k("ค", "6"), k("ต", "7"), k("จ", "8"), k("ข", "9"), k("ช", "0")),
            listOf(k("ๆ"), k("ไ"), m("ำ"), k("พ"), k("ะ"), m("ั"), m("ี"),
                k("ร"), k("น"), k("ย"), k("บ"), k("ล")),
            listOf(k("ฟ"), k("ห"), k("ก"), k("ด"), k("เ"), m("้"), m("่"),
                k("า"), k("ส"), k("ว"), k("ง"), k("ฃ")),
            listOf(shift, k("ผ"), k("ป"), k("แ"), k("อ"), m("ิ"), m("ื"),
                k("ท"), k("ม"), k("ใ"), k("ฝ"), delete),
            letterBottomRow("ไทย"),
        ),
    )

    private val thShift = KeyboardLayout(
        LayoutId.TH_SHIFT,
        listOf(
            // Kris's trimmed shift page: unused + - ◌ํ , ◌ฺ removed; the remaining keys widen to fill each row.
            listOf("๑", "๒", "๓", "๔", "๕", "๖", "๗", "๘", "๙", "๐").map { k(it) },
            listOf(k("\""), k("ฎ"), k("ฑ"), k("ธ"), m("ู"), m("๊"),
                k("ณ"), k("ฯ"), k("ญ"), k("ฐ")),
            listOf(k("ฤ"), k("ฆ"), k("ฏ"), k("โ"), k("ฌ"), m("็"), m("๋"),
                k("ษ"), k("ศ"), k("ซ"), k("."), k("ฅ")),
            listOf(shift, k("("), k(")"), k("ฉ"), k("ฮ"), m("์"),
                k("?"), k("ฒ"), k("ฬ"), k("ฦ"), delete),
            letterBottomRow("ไทย"),
        ),
    )

    private fun english(upper: Boolean): KeyboardLayout {
        fun c(s: String) = if (upper) s.uppercase() else s
        val shifted = listOf("!", "@", "#", "$", "%", "^", "&", "*", "(", ")")
        return KeyboardLayout(
            if (upper) LayoutId.EN_SHIFT else LayoutId.EN,
            listOf(
                // Number row, like Gboard's: hold a digit for the symbol above it on a PC keyboard.
                "1234567890".mapIndexed { i, ch -> KeySpec(ch.toString(), KeyAction.Text(ch.toString()), longPress = listOf(shifted[i])) },
                "qwertyuiop".map { k(c(it.toString())) },
                "asdfghjkl".map { k(c(it.toString())) } + k("?"),
                listOf(fn("Shift", KeyAction.Shift, 1.5f)) +
                    "zxcvbnm".map { k(c(it.toString())) } +
                    fn("Delete", KeyAction.Delete, 1.5f),
                englishBottomRow(),
            ),
        )
    }

    private fun d(c: String) = KeySpec(c, KeyAction.Text(c), width = 1.7f)
    private fun sym(c: String) = fn(c, KeyAction.Text(c))

    private val numpad = KeyboardLayout(
        LayoutId.NUMPAD,
        listOf(
            listOf(sym("+"), d("1"), d("2"), d("3"), sym("%")),
            listOf(sym("-"), d("4"), d("5"), d("6"), delete),
            listOf(sym("*"), d("7"), d("8"), d("9"), sym("@")),
            listOf(sym("/"), d(","), d("0"), d("."), sym("=")),
            listOf(
                fn("ABC", KeyAction.ToLetters, 1.4f, KeyStyle.Pill),
                fn("#+=", KeyAction.MoreSymbols),
                KeySpec("space", KeyAction.Space, width = 3.2f),
                fn("Enter", KeyAction.Enter, 1.4f, KeyStyle.Enter),
            ),
        ),
    )

    private val symbols = KeyboardLayout(
        LayoutId.SYMBOLS,
        listOf(
            listOf("@", "#", "฿", "$", "%", "&", "-", "+", "(", ")").map { k(it) },
            listOf("*", "\"", "'", ":", ";", "!", "?", "_", "/", "\\").map { k(it) },
            listOf(fn("123", KeyAction.MoreSymbols, 1.5f)) +
                listOf(",", ".", "~", "^", "[", "]", "{").map { k(it) } +
                fn("Delete", KeyAction.Delete, 1.5f),
            symbolBottomRow(),
        ),
    )

    /** Quick symbols shown in the strip above the numpad. */
    val numpadStrip: List<KeySpec> = listOf("(", ")", ":", ";", "\"", "฿", "$", "&", "#").map { k(it) }

    private val all: Map<LayoutId, KeyboardLayout> =
        listOf(th, thShift, english(false), english(true), numpad, symbols).associateBy { it.id }

    fun get(id: LayoutId): KeyboardLayout = all.getValue(id)
}
