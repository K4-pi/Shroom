package com.example.shroom.ui.map

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.fragment.app.commit
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.example.shroom.R
import com.example.shroom.data.Edibility
import com.example.shroom.data.MushroomTome
import com.example.shroom.data.ShroomPoint
import com.example.shroom.data.ShroomPointDb
import com.example.shroom.databinding.FragmentMapBinding
import com.example.shroom.map.ShroomTileSources
import com.example.shroom.sensors.CameraCapture
import com.example.shroom.sensors.CompassSensor
import com.example.shroom.sensors.GeoFix
import com.example.shroom.sensors.LocationTracker
import com.example.shroom.ui.glossary.MushroomDetailFragment
import com.example.shroom.util.isNetworkOnline
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.osmdroid.tileprovider.cachemanager.CacheManager
import org.osmdroid.events.MapEventsReceiver
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.CustomZoomButtonsController
import org.osmdroid.views.overlay.MapEventsOverlay
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.infowindow.InfoWindow
import java.io.File
import java.text.DateFormat
import java.util.Date

class MapFragment : Fragment() {
    private var _binding: FragmentMapBinding? = null
    private val binding get() = _binding!!

    private lateinit var locationTracker: LocationTracker
    private lateinit var compassSensor: CompassSensor
    private lateinit var cameraCapture: CameraCapture
    private lateinit var pointDb: ShroomPointDb
    private var youMarker: Marker? = null
    private val pointMarkers = mutableListOf<Marker>()
    private val detailBackCallback = object : OnBackPressedCallback(false) {
        /**
         * @brief Pops the point detail screen off the child back stack.
         * @return Nothing.
         */
        override fun handleOnBackPressed() {
            childFragmentManager.popBackStack()
        }
    }
    private var cacheBusy = false
    private var lastFix: GeoFix? = null
    private val dateFormat = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT)

    /**
     * @brief Requests location permission, then starts or retries updates.
     * @brief Updates the status panel with the user's choice.
     * @param result Permission results keyed by requested permission name.
     * @return Nothing.
     */
    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { result ->
        val granted =
            result[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
                result[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        if (granted) startLocationUpdates()
        updateStatusPanel()
    }

    /**
     * @brief Camera result handler: offers the species picker for saved
     * @brief captures and deletes the file otherwise.
     */
    private val takePictureLauncher = registerForActivityResult(
        ActivityResultContracts.TakePicture(),
    ) { saved ->
        val file = cameraCapture.takePending()
        if (!isAdded) {
            file?.delete()
            return@registerForActivityResult
        }
        if (saved && file != null && file.exists()) {
            describePoint(file.absolutePath)
        } else {
            file?.delete()
        }
    }

    /**
     * @brief Inflates the map screen and its view binding.
     * @param inflater Inflater from the parent fragment.
     * @param container Parent view group to inflate into (or null).
     * @param savedInstanceState Previous instance state, or null.
     * @return Root view of the map layout.
     */
    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        _binding = FragmentMapBinding.inflate(inflater, container, false)
        return binding.root
    }

    /**
     * @brief Builds sensors, database, map controls and back handling.
     * @brief Restores saved points and starts location updates on success.
     * @param view Inflated map view.
     * @param savedInstanceState Previous instance state, or null.
     * @return Nothing.
     */
    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        locationTracker = LocationTracker(requireContext())
        compassSensor = CompassSensor(requireContext())
        cameraCapture = CameraCapture(requireContext())
        pointDb = ShroomPointDb.get(requireContext())

        requireActivity().onBackPressedDispatcher.addCallback(viewLifecycleOwner, detailBackCallback)

        setupMap()
        binding.btnLocate.setOnClickListener { onLocateClicked() }
        binding.btnCache.setOnClickListener { onCacheClicked() }
        binding.btnPoint.setOnClickListener { onSavePointClicked() }

        childFragmentManager.addOnBackStackChangedListener {
            detailBackCallback.isEnabled = childFragmentManager.backStackEntryCount > 0
        }

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                compassSensor.headingDegrees.collectLatest { heading ->
                    youMarker?.rotation = heading
                    binding.map.invalidate()
                }
            }
        }

        if (hasLocationPermission()) {
            startLocationUpdates()
        } else {
            permissionLauncher.launch(
                arrayOf(
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION,
                ),
            )
        }
        loadSavedPoints()
        updateStatusPanel()
    }

    /**
     * @brief Applies the tile source, gestures, zoom bounds and "You" marker.
     * @return Nothing.
     */
    private fun setupMap() {
        binding.map.apply {
            setTileSource(ShroomTileSources.OSM_DE)
            setMultiTouchControls(true)
            zoomController.setVisibility(CustomZoomButtonsController.Visibility.NEVER)
            controller.setZoom(15.0)
            controller.setCenter(GeoPoint(50.08, 14.42))
            isTilesScaledToDpi = true
            maxZoomLevel = 19.0
            minZoomLevel = 3.0

            val marker = Marker(this).apply {
                title = "You"
                icon = ContextCompat.getDrawable(requireContext(), R.drawable.ic_self_arrow)
                setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
                setOnMarkerClickListener { _, _ -> false }
            }
            overlays.add(marker)
            youMarker = marker

            overlays.add(
                0,
                MapEventsOverlay(object : MapEventsReceiver {
                    /**
                     * @brief Closes any open find window when the map is tapped.
                     * @param p Geographic point of the tap.
                     * @return True, the tap was handled.
                     */
                    override fun singleTapConfirmedHelper(p: GeoPoint): Boolean {
                        InfoWindow.closeAllInfoWindowsOn(this@apply)
                        return true
                    }

                    /**
                     * @brief Ignores long presses on the map background.
                     * @param p Geographic point of the long press.
                     * @return False, so the press keeps bubbling.
                     */
                    override fun longPressHelper(p: GeoPoint): Boolean = false
                }),
            )
        }
    }

    /**
     * @brief Collects location fixes while STARTED and moves the "You" marker.
     * @brief Stores the newest fix for point saving and the status panel.
     * @return Nothing.
     */
    private fun startLocationUpdates() {
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                if (!locationTracker.hasPermission()) return@repeatOnLifecycle
                locationTracker.updates().collectLatest { fix ->
                    lastFix = fix
                    val point = GeoPoint(fix.latitude, fix.longitude)
                    youMarker?.apply {
                        position = point
                        setInfoWindow(null)
                    }
                    binding.map.invalidate()
                    updateStatusPanel()
                }
            }
        }
    }

    /**
     * @brief Animates the map to the current fix, requesting permission if missing.
     * @return Nothing.
     */
    private fun transformToUserLocation() {
        lastFix?.let {
            binding.map.controller.animateTo(GeoPoint(it.latitude, it.longitude))
        } ?: run {
            if (!hasLocationPermission()) {
                permissionLauncher.launch(
                    arrayOf(
                        Manifest.permission.ACCESS_FINE_LOCATION,
                        Manifest.permission.ACCESS_COARSE_LOCATION,
                    ),
                )
            }
        }
    }

    /**
     * @brief Centers the map on the forager's current position.
     * @return Nothing.
     */
    private fun onLocateClicked() {
        transformToUserLocation()
    }

    /**
     * @brief Caches the visible map area for offline use, guarding against
     * @brief a download already running.
     * @brief Reports completion or failure via toasts.
     * @return Nothing.
     */
    private fun onCacheClicked() {
        if (cacheBusy) return
        cacheBusy = true
        val map = binding.map
        Toast.makeText(requireContext(), R.string.caching_tiles, Toast.LENGTH_SHORT).show()
        CacheManager(map).downloadAreaAsync(
            requireContext(),
            map.boundingBox,
            map.zoomLevelDouble.toInt().coerceAtLeast(12),
            map.zoomLevelDouble.toInt().coerceAtMost(17).coerceAtLeast(12),
            object : CacheManager.CacheManagerCallback {
                override fun onTaskComplete() {
                    cacheBusy = false
                    if (!isAdded) return
                    Toast.makeText(requireContext(), R.string.cache_done, Toast.LENGTH_SHORT).show()
                }

                override fun updateProgress(
                    progress: Int,
                    currentZoomLevel: Int,
                    zoomMin: Int,
                    zoomMax: Int,
                ) = Unit

                override fun downloadStarted() = Unit

                override fun setPossibleTilesInArea(total: Int) = Unit

                override fun onTaskFailed(errors: Int) {
                    cacheBusy = false
                    if (!isAdded) return
                    Toast.makeText(
                        requireContext(),
                        getString(R.string.cache_failed, errors),
                        Toast.LENGTH_SHORT,
                    ).show()
                }
            },
        )
    }

    /**
     * @brief Refreshes the offline badge and the coordinates line.
     * @return Nothing.
     */
    private fun updateStatusPanel() {
        if (_binding == null) return
        binding.offlineBadge.isVisible = !requireContext().isNetworkOnline()

        val fix = lastFix
        binding.mapCoords.text = when {
            fix != null -> getString(
                R.string.coords_format,
                fix.latitude,
                fix.longitude,
                fix.accuracyMeters,
            )
            hasLocationPermission() -> getString(R.string.seeking_satellites)
            else -> getString(R.string.permission_location_rationale)
        }
    }

    /**
     * @brief Reports whether fine or coarse location permission is granted.
     * @return True when either permission is granted.
     */
    private fun hasLocationPermission(): Boolean {
        val fine = ContextCompat.checkSelfPermission(
            requireContext(),
            Manifest.permission.ACCESS_FINE_LOCATION,
        ) == PackageManager.PERMISSION_GRANTED
        val coarse = ContextCompat.checkSelfPermission(
            requireContext(),
            Manifest.permission.ACCESS_COARSE_LOCATION,
        ) == PackageManager.PERMISSION_GRANTED
        return fine || coarse
    }

    /**
     * @brief Opens the capture-or-preset question for the current GPS fix.
     * @brief Requires a live location fix; shows a toast otherwise.
     * @return Nothing.
     */
    private fun onSavePointClicked() {
        if (lastFix == null) {
            Toast.makeText(requireContext(), R.string.point_needs_gps, Toast.LENGTH_SHORT).show()
            return
        }
        MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.point_photo_prompt)
            .setMessage(R.string.point_photo_message)
            .setPositiveButton(R.string.point_photo_yes) { _, _ ->
                takePictureLauncher.launch(cameraCapture.newCaptureUri())
            }
            .setNegativeButton(R.string.point_photo_no) { _, _ ->
                describePoint(photoPath = null)
            }
            .show()
    }

    /**
     * @brief Offers the tome's species to identify the newly captured find.
     * @brief Cancelling discards the photo taken for this point.
     * @param photoPath Captured photo used as the point image, or null to
     *                  keep the tome illustration.
     * @return Nothing.
     */
    private fun describePoint(photoPath: String?) {
        val tome = MushroomTome.all.toTypedArray()
        val labels = arrayOfNulls<String>(tome.size)
        tome.forEachIndexed { i, mushroom ->
            labels[i] = "${mushroom.commonName} · ${mushroom.latinName}"
        }

        MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.point_pick_species)
            .setItems(labels) { _, which -> savePoint(tome[which].id, photoPath) }
            .setNegativeButton(android.R.string.cancel) { _, _ ->
                if (photoPath != null) File(photoPath).delete()
                Toast.makeText(requireContext(), R.string.point_discarded, Toast.LENGTH_SHORT)
                    .show()
            }            .show()
    }

    /**
     * @brief Persists the identified find at the current GPS fix and draws it.
     * @brief Storing happens off the main thread; the marker only shows on success.
     * @param mushroomId Tome id of the identified species.
     * @param photoPath Captured photo used as the point image, or null.
     * @return Nothing.
     */
    private fun savePoint(mushroomId: String, photoPath: String?) {
        val fix = lastFix ?: return
        val createdAt = System.currentTimeMillis()

        viewLifecycleOwner.lifecycleScope.launch {
            val id = withContext(Dispatchers.IO) {
                pointDb.insert(
                    ShroomPoint(
                        id = 0,
                        mushroomId = mushroomId,
                        latitude = fix.latitude,
                        longitude = fix.longitude,
                        createdAt = createdAt,
                        photoPath = photoPath,
                    ),
                )
            }
            if (!isAdded) return@launch
            addPointMarker(
                ShroomPoint(id, mushroomId, fix.latitude, fix.longitude, createdAt, photoPath),
            )
            Toast.makeText(requireContext(), R.string.point_saved, Toast.LENGTH_SHORT).show()
        }
    }

    /**
     * @brief Loads all saved points from the database and draws them.
     * @brief Database work happens off the main thread.
     * @return Nothing.
     */
    private fun loadSavedPoints() {
        viewLifecycleOwner.lifecycleScope.launch {
            val points = withContext(Dispatchers.IO) { pointDb.all() }
            if (!isAdded) return@launch
            points.forEach(::addPointMarker)
        }
    }

    /**
     * @brief Adds a marker for a saved point and attaches its delete info window.
     * @brief The icon colour reflects the species' edibility.
     * @param point Saved point drawn on the map.
     */
    private fun addPointMarker(point: ShroomPoint) {
        val mushroom = MushroomTome.byId(point.mushroomId)
        val marker = Marker(binding.map).apply {
            position = GeoPoint(point.latitude, point.longitude)
            relatedObject = point
            title = mushroom?.commonName ?: point.mushroomId
            subDescription = mushroom?.latinName
            if (point.photoPath == null) {
                snippet = getString(R.string.point_preset_note)
            }
            when (mushroom?.edibility) {
                Edibility.Edible -> setIcon(ContextCompat.getDrawable(requireContext(), R.drawable.marker_mushroom_good))
                Edibility.Caution -> setIcon(ContextCompat.getDrawable(requireContext(), R.drawable.marker_mushroom_caution))
                Edibility.Poisonous -> setIcon(ContextCompat.getDrawable(requireContext(), R.drawable.marker_mushroom_deadly))
                null -> Unit
            }
            setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
            setOnMarkerClickListener { clicked, _ ->
                onPointMarkerClicked(clicked)
                true
            }
        }
        marker.setInfoWindow(
            DeletePointInfoWindow(
                requireContext(),
                binding.map,
                onDetails = { showPointDetail(point) },
                onDelete = { deletePoint(point, marker) },
            ),
        )
        binding.map.overlays.add(marker)
        youMarker?.let { user ->
            binding.map.overlays.remove(user)
            binding.map.overlays.add(user)
        }
        pointMarkers += marker
        binding.map.invalidate()
    }

    /**
     * @brief Opens the tapped find, offering a chooser when several markers overlap.
     * @brief Only markers within a small screen radius of the tapped one are offered.
     * @param clicked Marker osmdroid reported under the tap.
     * @return Nothing.
     */
    private fun onPointMarkerClicked(clicked: Marker) {
        val neighbours = overlappingMarkers(clicked)
        if (neighbours.size == 1) {
            InfoWindow.closeAllInfoWindowsOn(binding.map)
            clicked.showInfoWindow()
            return
        }

        val labels = neighbours.map { marker ->
            val point = marker.relatedObject as ShroomPoint
            val name = MushroomTome.byId(point.mushroomId)?.commonName ?: point.mushroomId
            if (point.createdAt > 0) "$name · ${dateFormat.format(Date(point.createdAt))}" else name
        }.toTypedArray()

        MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.point_choose_title)
            .setItems(labels) { _, which ->
                InfoWindow.closeAllInfoWindowsOn(binding.map)
                neighbours[which].showInfoWindow()
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    /**
     * @brief Collects point markers drawn within a fingertip of the tapped marker.
     * @param clicked Marker whose screen position anchors the search.
     * @return Markers overlapping the tapped one, including the tapped marker.
     */
    private fun overlappingMarkers(clicked: Marker): List<Marker> {
        val projection = binding.map.projection
        val anchor = projection.toPixels(clicked.position, null)
        val radius = resources.displayMetrics.density * 30f
        return pointMarkers.filter { marker ->
            val other = projection.toPixels(marker.position, null)
            val dx = other.x - anchor.x
            val dy = other.y - anchor.y
            dx * dx + dy * dy <= radius * radius
        }
    }

    /**
     * @brief Opens the tome detail screen for a saved point over the map.
     * @brief The point's captured photo overrides the tome illustration.
     * @param point Saved point whose species page is opened.
     * @return Nothing.
     */
    private fun showPointDetail(point: ShroomPoint) {
        childFragmentManager.commit {
            replace(
                R.id.point_detail_host,
                MushroomDetailFragment.newInstance(point.mushroomId, point.photoPath),
            )
            addToBackStack("point_detail")
        }
    }

    /**
     * @brief Removes a saved point from the map and from the database,
     * @brief also deleting its captured photo if present.
     * @param point The saved point to remove.
     * @param marker The marker currently representing the point.
     * @return Nothing; the change is reflected on-screen and in the database.
     */
    private fun deletePoint(point: ShroomPoint, marker: Marker) {
        viewLifecycleOwner.lifecycleScope.launch {
            withContext(Dispatchers.IO) {
                pointDb.delete(point.id)
                point.photoPath?.let { File(it).delete() }
            }
            if (!isAdded) return@launch
            marker.closeInfoWindow()
            binding.map.overlays.remove(marker)
            pointMarkers.remove(marker)
            binding.map.invalidate()
            Toast.makeText(requireContext(), R.string.point_deleted, Toast.LENGTH_SHORT).show()
        }
    }

    /**
     * @brief Pauses tile loading and updates the status panel.
     * @brief Restores the map after the super call returns.
     * @return Nothing.
     */
    override fun onResume() {
        super.onResume()
        binding.map.onResume()
        updateStatusPanel()
    }

    /**
     * @brief Pauses the map's tile requests before the fragment loses focus.
     * @return Nothing.
     */
    override fun onPause() {
        binding.map.onPause()
        super.onPause()
    }

    /**
     * @brief Detaches the map and releases view binding and marker state.
     * @return Nothing.
     */
    override fun onDestroyView() {
        binding.map.onDetach()
        youMarker = null
        pointMarkers.clear()
        _binding = null
        super.onDestroyView()
    }
}
