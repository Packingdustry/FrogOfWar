package dev.packingdustry.frogofwar

import android.graphics.*
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Overlay

class FogOfWarOverlay(
    private val visitedPoints: MutableList<GeoPoint>,
    var discoveryRadiusMeters: Float = 50f // Rayon par défaut : 50 mètres
) : Overlay() {

    // Peinture pour le brouillard (noir à ~85% d'opacité)
    private val fogPaint = Paint().apply {
        color = Color.argb(250, 15, 15, 20)
        style = Paint.Style.FILL
    }

    // Peinture qui va "gommer" le brouillard
    private val clearPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR)
        style = Paint.Style.FILL
    }

    private val screenPoint = Point()

    override fun draw(canvas: Canvas, mapView: MapView, shadow: Boolean) {
        if (shadow) return

        val projection = mapView.projection
        val width = canvas.width.toFloat()
        val height = canvas.height.toFloat()

        // 1. Créer un calque temporaire (indispensable pour que PorterDuff.Mode.CLEAR
        // n'efface que le brouillard et pas la carte en dessous)
        val saveCount = canvas.saveLayer(0f, 0f, width, height, null)

        // 2. Remplir tout l'écran de brouillard
        canvas.drawRect(0f, 0f, width, height, fogPaint)

        // 3. Calculer le rayon en pixels selon le niveau de zoom actuel
        val radiusInPixels = projection.metersToPixels(discoveryRadiusMeters)

        // Si le rayon est visible à ce niveau de zoom
        if (radiusInPixels > 0.5f) {
            // Optionnel : Ajoute un léger flou sur les bords du cercle pour un effet "jeu vidéo"
            val blurRadius = (radiusInPixels * 0.25f).coerceAtLeast(1f)
            clearPaint.maskFilter = BlurMaskFilter(blurRadius, BlurMaskFilter.Blur.NORMAL)

            // 4. Percer des trous pour chaque point visité
            for (geoPoint in visitedPoints) {
                projection.toPixels(geoPoint, screenPoint)

                // Optimisation : ne dessiner que si le point est visible à l'écran
                if (screenPoint.x + radiusInPixels >= 0 && screenPoint.x - radiusInPixels <= width &&
                    screenPoint.y + radiusInPixels >= 0 && screenPoint.y - radiusInPixels <= height) {

                    canvas.drawCircle(
                        screenPoint.x.toFloat(),
                        screenPoint.y.toFloat(),
                        radiusInPixels,
                        clearPaint
                    )
                }
            }
        }

        // 5. Fusionner le calque sur la carte
        canvas.restoreToCount(saveCount)
    }
}