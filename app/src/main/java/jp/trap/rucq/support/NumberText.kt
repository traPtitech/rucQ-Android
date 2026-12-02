package jp.trap.rucq.support

import java.text.NumberFormat
import java.util.Locale

object NumberText {
    fun format(n: Double): String =
        if (n == Math.rint(n) && kotlin.math.abs(n) < 1e15) n.toLong().toString() else n.toString()

    private val grouped = NumberFormat.getIntegerInstance(Locale.JAPAN)

    fun grouped(n: Int): String = grouped.format(n)
}
