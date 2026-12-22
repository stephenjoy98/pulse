package io.github.stephenjoy98.pulse.touch

/**
 * Tells from the keyboard service's own description (`dumpsys input_method`) whether a password or PIN is being typed.
 * Plain Kotlin, tested on samples from Android 16 and 17.
 */
object PasswordBox {
    /**
     * True for a password or PIN box, false for any other or none, null when [dump] doesn't say. Only the box being
     * typed in counts; the dump also lists earlier ones, further down and without a heading of their own.
     */
    fun isOpen(dump: String): Boolean? {
        val lines = dump.lineSequence().iterator()
        var type: Int? = null
        while (lines.hasNext()) {
            val heading = lines.next().trim()
            if (heading in HEADINGS && lines.hasNext()) {
                val t = TYPE.find(lines.next())?.groupValues?.get(1)?.toLongOrNull(16)?.toInt() ?: continue
                if (isPassword(t)) return true
                type = type ?: t
            }
        }
        return if (type == null) null else false
    }

    /**
     * What tells one text box from another, while a keyboard is open for it; null if none is. Kept in memory only, to
     * notice that the keyboard may have changed.
     */
    fun field(dump: String): String? {
        if (SHOWN.find(dump)?.groupValues?.get(1) == "false") return null
        val lines = dump.lineSequence().map { it.trim() }.iterator()
        while (lines.hasNext()) {
            if (lines.next() in HEADINGS && lines.hasNext()) {
                val box = lines.next()
                if (TYPE.containsMatchIn(box)) return box + if (lines.hasNext()) " " + lines.next() else ""
            }
        }
        return null
    }

    /** Android's InputType: the kind of text in the lowest 4 bits, its variation in the next 8. */
    fun isPassword(inputType: Int): Boolean {
        val variation = inputType and 0xff0
        return when (inputType and 0xf) {
            1 -> variation == 0x80 || variation == 0x90 || variation == 0xe0 // password, shown password, web password
            2 -> variation == 0x10 // PIN
            else -> false
        }
    }

    // The service's own (Android 14+), then the app's and the keyboard's, for older versions.
    private val HEADINGS = setOf("curEditorInfo:", "mCurEditorInfo:", "mCurrentEditorInfo:", "mCurrentTextBoxAttribute:", "mInputEditorInfo:")
    private val SHOWN = Regex("""\bm?[iI]nputShown=(true|false)""")
    private val TYPE = Regex("inputType=0x([0-9a-f]+)")
}
