<?xml version="1.0" encoding="utf-8"?>
<RelativeLayout xmlns:android="http://schemas.android.com/apk/res/android"
android:layout_width="match_parent"
android:layout_height="match_parent">

<!-- La carte OpenStreetMap -->
<org.osmdroid.views.MapView
android:id="@+id/mapView"
android:layout_width="match_parent"
android:layout_height="match_parent" />

<!-- Bouton Paramètres (Rayon) -->
<Button
android:id="@+id/btnSettings"
android:layout_width="wrap_content"
android:layout_height="wrap_content"
android:text="⚙️ Rayon"
android:layout_alignParentTop="true"
android:layout_alignParentEnd="true"
android:layout_margin="16dp" />

<!-- Bouton Recentrer GPS -->
<Button
android:id="@+id/btnCenter"
android:layout_width="wrap_content"
android:layout_height="wrap_content"
android:text="📍 Ma position"
android:layout_alignParentBottom="true"
android:layout_alignParentEnd="true"
android:layout_margin="16dp" />

</RelativeLayout>