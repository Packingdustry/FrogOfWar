package dev.packingdustry.frogofwar

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Bundle
import android.widget.Button
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import org.osmdroid.config.Configuration
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.mylocation.GpsMyLocationProvider
import org.osmdroid.views.overlay.mylocation.MyLocationNewOverlay
import java.io.File

class MainActivity : AppCompatActivity(), LocationListener {

    private lateinit var mapView: MapView
    private lateinit var fogOverlay: FogOfWarOverlay
    private lateinit var locationOverlay: MyLocationNewOverlay
    private lateinit var locationManager: LocationManager

    private val visitedPoints = mutableListOf<GeoPoint>()
    private var currentRadius = 50f // Rayon par défaut en mètres
    private val minDistanceBetweenPoints = 10f // Enregistre un point tous les 10m minimum

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // IMPORTANT : Configuration d'osmdroid (User-Agent obligatoire pour télécharger les tuiles OSM)
        Configuration.getInstance().userAgentValue = packageName
        setContentView(R.layout.activity_main)

        // 1. Charger les données locales (préférences + historique des lieux visités)
        val prefs = getSharedPreferences("FogPrefs", Context.MODE_PRIVATE)
        currentRadius = prefs.getFloat("discovery_radius", 50f)
        loadVisitedPointsLocally()

        // 2. Configurer la carte OpenStreetMap
        mapView = findViewById(R.id.mapView)
        mapView.setTileSource(TileSourceFactory.MAPNIK)
        mapView.setMultiTouchControls(true)
        mapView.controller.setZoom(16.0)

        // 3. Ajouter le calque de Brouillard de Guerre
        fogOverlay = FogOfWarOverlay(visitedPoints, currentRadius)
        mapView.overlays.add(fogOverlay)

        // 4. Ajouter le petit curseur de position de l'utilisateur (au-dessus du brouillard)
        locationOverlay = MyLocationNewOverlay(GpsMyLocationProvider(this), mapView)
        locationOverlay.enableMyLocation()
        mapView.overlays.add(locationOverlay)

        // Centrer sur le dernier point connu au démarrage (ou Paris par défaut)
        if (visitedPoints.isNotEmpty()) {
            mapView.controller.setCenter(visitedPoints.last())
        } else {
            mapView.controller.setCenter(GeoPoint(48.8566, 2.3522))
        }

        // 5. Boutons de l'interface
        findViewById<Button>(R.id.btnCenter).setOnClickListener {
            locationOverlay.myLocation?.let {
                mapView.controller.animateTo(it)
            }
        }

        findViewById<Button>(R.id.btnSettings).setOnClickListener {
            showRadiusSettingsDialog()
        }

        // 6. Vérifier et demander la permission GPS
        checkLocationPermission()
    }

    // --- GESTION DU GPS ---
    private fun checkLocationPermission() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION)
            != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(
                this,
                arrayOf(Manifest.permission.ACCESS_FINE_LOCATION),
                100
            )
        } else {
            startLocationUpdates()
        }
    }

    @SuppressLint("MissingPermission")
    private fun startLocationUpdates() {
        locationManager = getSystemService(Context.LOCATION_SERVICE) as LocationManager
        // Mise à jour toutes les 2 secondes ou tous les 5 mètres
        locationManager.requestLocationUpdates(LocationManager.GPS_PROVIDER, 2000L, 5f, this)
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == 100 && grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
            startLocationUpdates()
        }
    }

    override fun onLocationChanged(location: Location) {
        val newPoint = GeoPoint(location.latitude, location.longitude)

        // Vérifier si on a suffisamment bougé depuis le dernier point enregistré
        // (évite de saturer la mémoire quand on reste immobile)
        if (visitedPoints.isEmpty() || visitedPoints.last().distanceToAsDouble(newPoint) >= minDistanceBetweenPoints) {
            visitedPoints.add(newPoint)
            savePointLocally(newPoint)
            mapView.invalidate() // Redessine la carte et dissipe le brouillard
        }
    }

    // --- SAUVEGARDE LOCALE (100% hors-ligne / interne) ---
    private fun savePointLocally(point: GeoPoint) {
        val file = File(filesDir, "visited_points.csv")
        file.appendText("${point.latitude},${point.longitude}\n")
    }

    private fun loadVisitedPointsLocally() {
        val file = File(filesDir, "visited_points.csv")
        if (!file.exists()) return

        file.forEachLine { line ->
            val parts = line.split(",")
            if (parts.size == 2) {
                val lat = parts[0].toDoubleOrNull()
                val lon = parts[1].toDoubleOrNull()
                if (lat != null && lon != null) {
                    visitedPoints.add(GeoPoint(lat, lon))
                }
            }
        }
    }

    // --- PARAMÈTRES (Réglage du rayon) ---
    private fun showRadiusSettingsDialog() {
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(50, 40, 50, 10)
        }

        val label = TextView(this).apply {
            text = "Rayon de découverte : ${currentRadius.toInt()} mètres"
            textSize = 16f
        }

        val seekBar = SeekBar(this).apply {
            max = 500 // Jusqu'à 500m
            progress = currentRadius.toInt()
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                    val validProgress = progress.coerceAtLeast(10) // Minimum 10m
                    label.text = "Rayon de découverte : $validProgress mètres"
                }
                override fun onStartTrackingTouch(seekBar: SeekBar?) {}
                override fun onStopTrackingTouch(seekBar: SeekBar?) {}
            })
        }

        layout.addView(label)
        layout.addView(seekBar)

        AlertDialog.Builder(this)
            .setTitle("Paramètres du Brouillard")
            .setView(layout)
            .setPositiveButton("Valider") { _, _ ->
                currentRadius = seekBar.progress.coerceAtLeast(10).toFloat()
                fogOverlay.discoveryRadiusMeters = currentRadius

                // Sauvegarder dans les préférences
                getSharedPreferences("FogPrefs", Context.MODE_PRIVATE)
                    .edit()
                    .putFloat("discovery_radius", currentRadius)
                    .apply()

                // Rafraîchir la carte immédiatement
                mapView.invalidate()
            }
            .setNegativeButton("Annuler", null)
            .show()
    }

    // --- CYCLE DE VIE DE LA CARTE ---
    override fun onResume() {
        super.onResume()
        mapView.onResume()
    }

    override fun onPause() {
        super.onPause()
        mapView.onPause()
    }
}