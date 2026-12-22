package com.aminsambung.aland

import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.atan
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin
import kotlin.math.tan

/** Perhitungan waktu shalat (astronomis, metode Kemenag RI: Subuh 20 derajat, Isya 18 derajat, ihtiyath 2 menit). Hasilnya perkiraan. */
object Prayer {
    private fun fixAngle(a: Double) = a - 360.0 * floor(a / 360.0)
    private fun fixHour(a: Double) = a - 24.0 * floor(a / 24.0)
    private fun sind(d: Double) = sin(Math.toRadians(d))
    private fun cosd(d: Double) = cos(Math.toRadians(d))
    private fun tand(d: Double) = tan(Math.toRadians(d))

    private fun julian(y0: Int, m0: Int, d: Int): Double {
        var y = y0
        var m = m0
        if (m <= 2) { y -= 1; m += 12 }
        val a = floor(y / 100.0)
        val b = 2 - a + floor(a / 4.0)
        return floor(365.25 * (y + 4716)) + floor(30.6001 * (m + 1)) + d + b - 1524.5
    }

    private fun sunPos(jd: Double): DoubleArray {
        val dd = jd - 2451545.0
        val g = fixAngle(357.529 + 0.98560028 * dd)
        val q = fixAngle(280.459 + 0.98564736 * dd)
        val l = fixAngle(q + 1.915 * sind(g) + 0.020 * sind(2 * g))
        val e = 23.439 - 0.00000036 * dd
        val ra = fixHour(Math.toDegrees(atan2(cosd(e) * sind(l), cosd(l))) / 15.0)
        val eqt = q / 15.0 - ra
        val decl = Math.toDegrees(asin(sind(e) * sind(l)))
        return doubleArrayOf(decl, eqt)
    }

    /** Jam desimal lokal untuk [Subuh, Terbit, Zuhur, Ashar, Magrib, Isya]. */
    fun times(year: Int, month: Int, day: Int, lat: Double, lon: Double, tz: Double): DoubleArray {
        val jd = julian(year, month, day) - lon / 360.0
        fun midDay(t: Double) = fixHour(12 - sunPos(jd + t)[1])
        fun sunAngleTime(angle: Double, t: Double, ccw: Boolean): Double {
            val decl = sunPos(jd + t)[0]
            val noon = midDay(t)
            val x = ((-sind(angle) - sind(decl) * sind(lat)) / (cosd(decl) * cosd(lat))).coerceIn(-1.0, 1.0)
            val tt = Math.toDegrees(acos(x)) / 15.0
            return noon + (if (ccw) -tt else tt)
        }
        fun asr(t: Double): Double {
            val decl = sunPos(jd + t)[0]
            val angle = -Math.toDegrees(atan(1.0 / (1 + tand(abs(lat - decl)))))
            return sunAngleTime(angle, t, false)
        }
        val raw = doubleArrayOf(
            sunAngleTime(20.0, 5 / 24.0, true),
            sunAngleTime(0.833, 6 / 24.0, true),
            midDay(12 / 24.0),
            asr(13 / 24.0),
            sunAngleTime(0.833, 18 / 24.0, false),
            sunAngleTime(18.0, 18 / 24.0, false)
        )
        val ih = doubleArrayOf(2.0, -2.0, 2.0, 2.0, 2.0, 2.0)
        return DoubleArray(6) { fixHour(raw[it] + tz - lon / 15.0 + ih[it] / 60.0) }
    }
}
