package dev.packingdustry.frogofwar

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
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

class MainActivity : AppCompatActivity() {

    private lateinit var mapView: MapView
    private lateinit var fogOverlay: FogOfWarOverlay
    private lateinit var locationOverlay: MyLocationNewOverlay
    private var currentRadius = 50f

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        Configuration.getInstance().userAgentValue = packageName
        setContentView(R.layout.activity_main)

        // 1. Charger les préférences et les points enregistrés
        val prefs = getSharedPreferences("FogPrefs", Context.MODE_PRIVATE)
        currentRadius = prefs.getFloat("discovery_radius", 50f)
        LocationTrackingService.loadVisitedPointsLocally(filesDir)

        // 2. Configurer la carte OpenStreetMap
        mapView = findViewById(R.id.mapView)
        mapView.setTileSource(TileSourceFactory.MAPNIK)
        mapView.setMultiTouchControls(true)
        mapView.controller.setZoom(16.0)

        // 3. Ajouter le calque de Brouillard de Guerre relié à la liste du Service
        fogOverlay = FogOfWarOverlay(LocationTrackingService.visitedPoints, currentRadius)
        mapView.overlays.add(fogOverlay)

        // 4. Curseur de position actuelle
        locationOverlay = MyLocationNewOverlay(GpsMyLocationProvider(this), mapView)
        locationOverlay.enableMyLocation()
        mapView.overlays.add(locationOverlay)

        if (LocationTrackingService.visitedPoints.isNotEmpty()) {
            mapView.controller.setCenter(LocationTrackingService.visitedPoints.last())
        } else {
            mapView.controller.setCenter(GeoPoint(48.8566, 2.3522))
        }

        // Rafraîchir la carte dès que le service enregistre un nouveau point
        LocationTrackingService.onNewPointAdded = {
            runOnUiThread { mapView.invalidate() }
        }

        // 5. Boutons
        findViewById<Button>(R.id.btnCenter).setOnClickListener {
            locationOverlay.myLocation?.let { mapView.controller.animateTo(it) }
        }

        findViewById<Button>(R.id.btnSettings).setOnClickListener {
            showRadiusSettingsDialog()
        }

        // 6. Vérifier les permissions et lancer le service H24
        checkPermissionsAndStartService()
    }

    private fun checkPermissionsAndStartService() {
        val permissionsNeeded = mutableListOf<String>()

        if (ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION)
            != PackageManager.PERMISSION_GRANTED) {
            permissionsNeeded.add(Manifest.permission.ACCESS_FINE_LOCATION)
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) {
                permissionsNeeded.add(Manifest.permission.POST_NOTIFICATIONS)
            }
        }

        if (permissionsNeeded.isNotEmpty()) {
            ActivityCompat.requestPermissions(this, permissionsNeeded.toTypedArray(), 100)
        } else {
            onBasePermissionsGranted()
        }
    }

    private fun onBasePermissionsGranted() {
        // 1. Lancer le service GPS H24
        val serviceIntent = Intent(this, LocationTrackingService::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            startForegroundService(serviceIntent)
        } else {
            startService(serviceIntent)
        }

        // 2. Demander la localisation "Toujours autoriser" (Arrière-plan) sur Android 10+
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_BACKGROUND_LOCATION)
                != PackageManager.PERMISSION_GRANTED) {
                ActivityCompat.requestPermissions(
                    this,
                    arrayOf(Manifest.permission.ACCESS_BACKGROUND_LOCATION),
                    101
                )
            }
        }

        // 3. Demander de désactiver les restrictions de batterie pour tourner en veille H24
        requestIgnoreBatteryOptimizations()
    }

    @SuppressLint("BatteryLife")
    private fun requestIgnoreBatteryOptimizations() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
            if (!pm.isIgnoringBatteryOptimizations(packageName)) {
                val intent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
                    data = Uri.parse("package:$packageName")
                }
                startActivity(intent)
            }
        }
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == 100) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION)
                == PackageManager.PERMISSION_GRANTED) {
                onBasePermissionsGranted()
            }
        }
    }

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
            max = 500
            progress = currentRadius.toInt()
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                    val validProgress = progress.coerceAtLeast(10)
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

                getSharedPreferences("FogPrefs", Context.MODE_PRIVATE)
                    .edit()
                    .putFloat("discovery_radius", currentRadius)
                    .apply()

                mapView.invalidate()
            }
            .setNegativeButton("Annuler", null)
            .show()
    }

    override fun onResume() {
        super.onResume()
        mapView.onResume()
        mapView.invalidate() // Affiche tous les points découverts pendant que l'app était fermée
    }

    override fun onPause() {
        super.onPause()
        mapView.onPause()
    }

    override fun onDestroy() {
        super.onDestroy()
        LocationTrackingService.onNewPointAdded = null
    }
}
