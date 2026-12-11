package dev.packingdustry.frogofwar

import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import org.osmdroid.util.GeoPoint
import java.io.File

class LocationTrackingService : Service(), LocationListener {

    companion object {
        val visitedPoints = mutableListOf<GeoPoint>()
        var onNewPointAdded: (() -> Unit)? = null
        private var isLoaded = false

        fun loadVisitedPointsLocally(filesDir: File) {
            if (isLoaded) return
            isLoaded = true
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
    }

    private lateinit var locationManager: LocationManager
    private var wakeLock: PowerManager.WakeLock? = null
    private val minDistanceBetweenPoints = 10f // 10 mètres minimum entre deux points

    override fun onCreate() {
        super.onCreate()
        loadVisitedPointsLocally(filesDir)

        // Empêche le processeur de s'endormir totalement quand l'écran est éteint
        val powerManager = getSystemService(Context.POWER_SERVICE) as PowerManager
        wakeLock = powerManager.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "FrogOfWar::GpsWakeLock")
        wakeLock?.acquire()

        startForegroundNotification()
        startLocationUpdates()
    }

    private fun startForegroundNotification() {
        val channelId = "frog_of_war_gps_channel"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                channelId,
                "Exploration GPS en arrière-plan",
                NotificationManager.IMPORTANCE_LOW
            )
            val manager = getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(channel)
        }

        val pendingIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(this, channelId)
            .setContentTitle("🐸 Frog of War actif")
            .setContentText("Découverte de la carte en cours en arrière-plan...")
            .setSmallIcon(android.R.drawable.ic_menu_mylocation)
            .setContentIntent(pendingIntent)
            .setOngoing(true)
            .build()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(1, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION)
        } else {
            startForeground(1, notification)
        }
    }

    @SuppressLint("MissingPermission")
    private fun startLocationUpdates() {
        locationManager = getSystemService(Context.LOCATION_SERVICE) as LocationManager
        locationManager.requestLocationUpdates(LocationManager.GPS_PROVIDER, 2000L, 5f, this)
    }

    override fun onLocationChanged(location: Location) {
        val newPoint = GeoPoint(location.latitude, location.longitude)

        if (visitedPoints.isEmpty() || visitedPoints.last().distanceToAsDouble(newPoint) >= minDistanceBetweenPoints) {
            visitedPoints.add(newPoint)
            val file = File(filesDir, "visited_points.csv")
            file.appendText("${newPoint.latitude},${newPoint.longitude}\n")

            // Si l'application est ouverte à l'écran, on rafraîchit la carte en direct
            onNewPointAdded?.invoke()
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // START_STICKY force Android à relancer le service s'il venait à manquer de mémoire
        return START_STICKY
    }

    override fun onDestroy() {
        super.onDestroy()
        wakeLock?.let { if (it.isHeld) it.release() }
        locationManager.removeUpdates(this)
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
