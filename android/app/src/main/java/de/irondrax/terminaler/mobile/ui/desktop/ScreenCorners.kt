package de.irondrax.terminaler.mobile.ui.desktop

import android.annotation.SuppressLint
import android.os.Build
import android.view.RoundedCorner
import android.view.View
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

/** Abstand zum Bildschirmrand, damit abgerundete Ecken nichts verdecken (z. B. das X maximierter Fenster). */
object ScreenCorners {
    /** Der Rand links/rechts und oben/unten in Pixeln. */
    data class Inset(val horizontal: Float, val vertical: Float)

    /**
     * Kleinster Rand, bei dem alle vier Ecken eines Rechtecks innerhalb der Rundung liegen.
     * Die Ecke wird so auf den Kreisbogen gelegt, dass möglichst wenig Fläche verloren geht:
     * Im Querformat ist Höhe kostbar, deshalb fällt der Rand vor allem links und rechts an.
     */
    fun inset(radius: Float, width: Int, height: Int): Inset {
        if (radius <= 0f || width <= 0 || height <= 0) return Inset(0f, 0f)
        val angle = atan2(width.toFloat(), height.toFloat())
        return Inset(radius * (1 - cos(angle)), radius * (1 - sin(angle)))
    }

    /** Größter Eckenradius des Bildschirms in Pixeln. */
    fun radius(view: View): Float {
        val density = view.resources.displayMetrics.density
        val reported = reportedRadius(view)
        // Etwas Zugabe: Die Rundungen vieler Handys sind weicher als ein genauer Kreisbogen.
        return if (reported > 0) reported * 1.1f else UNKNOWN_RADIUS_DP * density
    }

    @SuppressLint("DiscouragedApi", "InternalInsetResource")
    private fun reportedRadius(view: View): Int {
        if (Build.VERSION.SDK_INT >= 31) {
            val insets = view.rootWindowInsets ?: return 0
            return listOf(
                RoundedCorner.POSITION_TOP_LEFT, RoundedCorner.POSITION_TOP_RIGHT,
                RoundedCorner.POSITION_BOTTOM_LEFT, RoundedCorner.POSITION_BOTTOM_RIGHT,
            ).maxOf { insets.getRoundedCorner(it)?.radius ?: 0 }
        }
        val id = view.resources.getIdentifier("rounded_corner_radius", "dimen", "android")
        return if (id != 0) view.resources.getDimensionPixelSize(id) else 0
    }

    /** Falls das Handy keinen Radius nennt. */
    private const val UNKNOWN_RADIUS_DP = 24f
}
