package com.slpixe.glide

object Slots {
    @JvmStatic
    fun letter(index: Int): String {
        var n = index
        val result = StringBuilder()
        do {
            result.append('A' + n % 26)
            n = n / 26 - 1
        } while (n >= 0)
        return result.reverse().toString()
    }

    @JvmStatic
    fun afterSwap(current: Int, from: Int, to: Int) =
        when (current) {
            from -> to
            to -> from
            else -> current
        }
}
