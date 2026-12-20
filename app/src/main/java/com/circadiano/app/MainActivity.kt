package com.circadiano.app

import android.Manifest
import android.annotation.SuppressLint
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.CancellationSignal
import android.os.Handler
import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.circadiano.app.ui.AppViewModel
import com.circadiano.app.ui.CircadianoApp
import com.circadiano.core.model.LocationSnapshot
import com.circadiano.core.model.LocationSource
import java.time.Instant
import java.time.ZoneId
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private val viewModel: AppViewModel by viewModels()
    private val mainHandler = Handler(Looper.getMainLooper())
    private var activeListener: LocationListener? = null
    private var activeFix: CancellationSignal? = null
    private var activeTimeout: Runnable? = null

    private val locationPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) resolveApproximateLocation(forceFresh = true)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleLaunchIntent(intent)
        setContent {
            CircadianoApp(
                viewModel = viewModel,
                requestApproximateLocation = ::requestApproximateLocation,
                cancelLocationRequest = ::cancelLocationRequest,
            )
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleLaunchIntent(intent)
    }

    private fun handleLaunchIntent(intent: Intent?) {
        if (intent == null) return
        val openSignal = intent.getBooleanExtra(com.circadiano.app.widget.WidgetIntents.EXTRA_OPEN_SIGNAL, false)
        val route = intent.getStringExtra(com.circadiano.app.widget.WidgetIntents.EXTRA_OPEN_ROUTE)
        if (openSignal || !route.isNullOrBlank()) {
            viewModel.consumeLaunchRequest(
                openSignalSheet = openSignal,
                openRoute = route,
            )
        }
    }

    override fun onStart() {
        super.onStart()
        viewModel.onVisibilityChanged(true)
    }

    override fun onStop() {
        cancelLocationRequest()
        viewModel.onVisibilityChanged(false)
        super.onStop()
    }

    override fun onResume() {
        super.onResume()
        viewModel.reconcileAlarms()
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION) != PackageManager.PERMISSION_GRANTED) return
        lifecycleScope.launch {
            val loaded = viewModel.state.first { it.preferencesLoaded }
            val source = loaded.location.source
            if (source == LocationSource.TIMEZONE_ESTIMATE || source == LocationSource.DEVICE_APPROXIMATE) {
                resolveApproximateLocation(forceFresh = source == LocationSource.TIMEZONE_ESTIMATE)
            }
        }
    }

    override fun onDestroy() {
        cancelLocationRequest()
        super.onDestroy()
    }

    private fun requestApproximateLocation() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED) {
            resolveApproximateLocation(forceFresh = true)
        } else {
            locationPermission.launch(Manifest.permission.ACCESS_COARSE_LOCATION)
        }
    }

    @SuppressLint("MissingPermission")
    private fun resolveApproximateLocation(forceFresh: Boolean) {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION) != PackageManager.PERMISSION_GRANTED) return
        val manager = getSystemService(LocationManager::class.java) ?: return
        val lastKnown = manager.getProviders(true)
            .mapNotNull { provider -> runCatching { manager.getLastKnownLocation(provider) }.getOrNull() }
            .maxByOrNull { it.time }
        val freshEnough = lastKnown != null && Instant.now().toEpochMilli() - lastKnown.time < 15 * 60_000L
        if (lastKnown != null && (freshEnough || !forceFresh)) {
            applyLocation(lastKnown)
            if (freshEnough) return
        }
        requestFreshFix(manager, lastKnown)
    }

    @SuppressLint("MissingPermission")
    private fun requestFreshFix(manager: LocationManager, fallback: Location?) {
        cancelLocationRequest()
        val delivered = AtomicBoolean(false)
        fun complete(location: Location?) {
            if (!delivered.compareAndSet(false, true)) return
            cancelLocationRequest()
            when {
                location != null -> applyLocation(location)
                fallback != null -> applyLocation(fallback)
            }
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val preferred = listOf(
                LocationManager.NETWORK_PROVIDER,
                LocationManager.GPS_PROVIDER,
                LocationManager.PASSIVE_PROVIDER,
            )
            val chosen = preferred.firstOrNull { manager.isProviderEnabled(it) }
                ?: manager.getProviders(true).firstOrNull()
            if (chosen == null) {
                complete(fallback)
                return
            }
            val signal = CancellationSignal()
            activeFix = signal
            runCatching {
                manager.getCurrentLocation(chosen, signal, mainExecutor) { location ->
                    if (activeFix === signal) complete(location)
                }
            }.onFailure {
                complete(fallback)
                return
            }
            val timeout = Runnable { complete(fallback) }
            activeTimeout = timeout
            mainHandler.postDelayed(timeout, 12_000L)
            return
        }

        val provider = manager.getProviders(true).firstOrNull() ?: run {
            complete(fallback)
            return
        }
        val listener = object : LocationListener {
            override fun onLocationChanged(location: Location) {
                if (activeListener === this) complete(location)
            }
            override fun onProviderEnabled(provider: String) = Unit
            override fun onProviderDisabled(provider: String) = Unit
            @Deprecated("Deprecated in Java")
            override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) = Unit
        }
        activeListener = listener
        runCatching {
            manager.requestLocationUpdates(provider, 0L, 0f, listener, Looper.getMainLooper())
        }.onFailure {
            complete(fallback)
            return
        }
        val timeout = Runnable { complete(fallback) }
        activeTimeout = timeout
        mainHandler.postDelayed(timeout, 12_000L)
    }

    private fun cancelLocationRequest() {
        val signal = activeFix
        activeFix = null
        signal?.cancel()
        activeTimeout?.let(mainHandler::removeCallbacks)
        activeTimeout = null
        val listener = activeListener
        activeListener = null
        if (listener != null) {
            runCatching {
                getSystemService(LocationManager::class.java)?.removeUpdates(listener)
            }
        }
    }

    private fun applyLocation(location: Location) {
        viewModel.updateLocation(
            LocationSnapshot(
                latitude = location.latitude,
                longitude = location.longitude,
                timeZoneId = ZoneId.systemDefault().id,
                source = LocationSource.DEVICE_APPROXIMATE,
                accuracyMeters = location.accuracy,
                displayName = "Approximate location",
                capturedAt = Instant.now(),
            ),
        )
    }
}
