package com.kodawick.smartmeterpak.ui

/** Keeps only digits, turning Urdu and Arabic digits into 0-9, plus any character in [extra] (such as "."). */
fun String.asciiDigits(extra: String = ""): String = buildString {
    for (c in this@asciiDigits) {
        val d = Character.digit(c, 10)
        if (d >= 0) append('0' + d) else if (c in extra) append(c)
    }
}
