package com.example.electroroutecyl.ui.map

import android.Manifest
import android.annotation.SuppressLint
import android.app.AlertDialog
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.location.Location
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.KeyEvent
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.widget.ArrayAdapter
import android.widget.EditText
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.core.graphics.createBitmap
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import com.example.electroroutecyl.BuildConfig
import com.example.electroroutecyl.R
import com.example.electroroutecyl.data.model.ChargingStation
import com.example.electroroutecyl.data.model.InsufficientBatteryInfo
import com.example.electroroutecyl.data.model.RouteCalculation
import com.example.electroroutecyl.data.model.RouteInfo
import com.example.electroroutecyl.data.model.RouteResultMode
import com.example.electroroutecyl.data.model.RouteType
import com.example.electroroutecyl.databinding.FragmentMapBinding
import com.example.electroroutecyl.databinding.StationBottomSheetBinding
import com.example.electroroutecyl.viewmodel.MapViewModel
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.maps.CameraUpdateFactory
import com.google.android.gms.maps.GoogleMap
import com.google.android.gms.maps.GoogleMap.OnMarkerClickListener
import com.google.android.gms.maps.OnMapReadyCallback
import com.google.android.gms.maps.SupportMapFragment
import com.google.android.gms.maps.model.BitmapDescriptor
import com.google.android.gms.maps.model.BitmapDescriptorFactory
import com.google.android.gms.maps.model.CameraPosition
import com.google.android.gms.maps.model.LatLng
import com.google.android.gms.maps.model.Marker
import com.google.android.gms.maps.model.MarkerOptions
import com.google.android.gms.maps.model.PolylineOptions
import com.google.android.gms.tasks.CancellationTokenSource
import com.google.android.libraries.places.api.Places
import com.google.android.libraries.places.api.model.Place
import com.google.android.libraries.places.api.net.FetchPlaceRequest
import com.google.android.libraries.places.api.net.FindAutocompletePredictionsRequest
import com.google.android.libraries.places.api.net.PlacesClient
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.button.MaterialButton
import com.google.maps.android.PolyUtil
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import kotlin.math.abs
import com.example.electroroutecyl.viewmodel.MapUserMessage
import com.example.electroroutecyl.viewmodel.MapUserMessageType
import com.example.electroroutecyl.viewmodel.RoutePlanningFailure
import android.text.Editable
import android.text.TextWatcher
import com.google.android.libraries.places.api.model.AutocompletePrediction
import com.google.android.libraries.places.api.model.AutocompleteSessionToken
import android.util.Log


/**
 * Pantalla del mapa para buscar destinos, planificar rutas y consultar cargadores.
 */
class MapFragment : Fragment(), OnMapReadyCallback, SensorEventListener {

    private var _binding: FragmentMapBinding? = null
    private val binding get() = _binding!!

    private val viewModel: MapViewModel by viewModels()

    private var googleMap: GoogleMap? = null
    private lateinit var placesClient: PlacesClient

    private lateinit var sensorManager: SensorManager
    private var accelerometerSensor: Sensor? = null
    private var magneticFieldSensor: Sensor? = null
    private var lastAccelerometerValues: FloatArray? = null
    private var lastMagneticValues: FloatArray? = null
    private var orientationUpdatesRunning = false

    private var currentLocation: LatLng? = null
    private var destination: LatLng? = null
    private var destinationTitle: String = ""
    private var selectedOrigin: LatLng? = null
    private var selectedOriginTitle: String = ""

    private var temporarySavedPlaceMarker: Marker? = null
    private var destinationMarker: Marker? = null
    private var selectedOriginMarker: Marker? = null
    private var selectedOriginMarkerVisible = false
    private var userLocationMarker: Marker? = null
    private var lastUserBearing: Float = 0f
    private var lastCameraBearingUpdateTime = 0L

    private var routeDetailsExpanded = false
    private var currentRouteEncodedPolyline: String? = null
    private var currentRouteCalculation: RouteCalculation? = null
    private var routeActive = false
    private var routeCancelledByUser = false
    private var routeUsesManualOriginAsWaypoint = false

    private var navigationCameraFollowEnabled = false

    private var lastRouteBatteryPercent: Int? = null
    private var lastRouteType: RouteType? = null
    private var lastRouteRecalculationTime = 0L
    private var isRouteRecalculationInProgress = false
    private var locationUpdatesRunning = false
    private var lastTemperatureUpdateTime = 0L
    private var hasSelectedVehicle = false

    private val stationMarkers = mutableMapOf<String, ChargingStation>()
    private val stationMapMarkers = mutableMapOf<String, Marker>()
    private val stationIconCache = mutableMapOf<Int, BitmapDescriptor>()
    private var lastStationMarkerSize: Int? = null

    private val navigationCameraHandler = Handler(Looper.getMainLooper())
    private val routeCalculationTimeoutHandler = Handler(Looper.getMainLooper())

    private val routeCalculationTimeoutRunnable = Runnable {
        if (isRouteCalculationInProgress && isFragmentViewAlive()) {
            Log.e("ROUTE_TIMEOUT", "El cálculo de ruta ha superado el tiempo máximo.")
            cancelRouteCalculationByTimeout()
        }
    }

    private var currentStationBottomSheet: BottomSheetDialog? = null
    private var currentRouteLoadingDialog: AlertDialog? = null
    private var isRouteCalculationInProgress = false
    private var lastCalculateRouteClickTime = 0L
    private var incomingOriginHandled = false
    private var incomingDestinationHandled = false
    private var pendingExternalOrigin: ExternalRoutePoint? = null
    private var pendingExternalDestination: ExternalDestination? = null

    /**
     * Distingue si la búsqueda del mapa afecta al origen o al destino.
     */
    private enum class SearchTarget {
        ORIGIN,
        DESTINATION
    }

    private data class ExternalDestination(
        val lat: Double,
        val lng: Double,
        val name: String
    )

    private data class ExternalRoutePoint(
        val lat: Double,
        val lng: Double,
        val name: String
    )

    private var activeSearchTarget = SearchTarget.DESTINATION
    private val searchSuggestionsHandler = Handler(Looper.getMainLooper())
    private var searchSuggestionsRunnable: Runnable? = null
    private var suppressSearchTextWatcher = false

    private var originAutocompleteSessionToken: AutocompleteSessionToken? = null
    private var destinationAutocompleteSessionToken: AutocompleteSessionToken? = null

    private var latestSuggestionsQuery: String = ""
    private var latestSuggestionsTarget: SearchTarget = SearchTarget.DESTINATION

    private val resumeNavigationCameraRunnable = Runnable {
        if (routeActive && !isPlanningFromManualOrigin() && isFragmentViewAlive()) {
            enableNavigationCameraFollow()
        }
    }

    private val fusedLocationClient by lazy {
        LocationServices.getFusedLocationProviderClient(requireActivity())
    }

    private val locationRequest: LocationRequest by lazy {
        LocationRequest.Builder(
            Priority.PRIORITY_HIGH_ACCURACY,
            LOCATION_UPDATE_INTERVAL_MS
        )
            .setMinUpdateIntervalMillis(LOCATION_FASTEST_INTERVAL_MS)
            .setMinUpdateDistanceMeters(LOCATION_MIN_DISTANCE_METERS)
            .build()
    }

    private val locationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (!isFragmentViewAlive()) {
            return@registerForActivityResult
        }

        if (granted) {
            moveToUserLocation()
            startLocationUpdatesIfPossible()
        } else {
            Toast.makeText(
                requireContext(),
                getString(R.string.location_permission_denied),
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    private val locationCallback = object : LocationCallback() {

    /**
     * Recibe nuevas ubicaciones y actualiza el estado de navegación del mapa.
     */
    override fun onLocationResult(locationResult: LocationResult) {
            if (!isFragmentViewAlive()) {
                return
            }

            val location = locationResult.lastLocation ?: return
            handleLocationUpdate(location)
        }
    }

    /**
     * Indica si el mapa conserva una ruta activa visible para el usuario.
     */
    fun hasActiveRoute(): Boolean {
        return routeActive &&
                (currentRouteEncodedPolyline != null ||
                        currentRouteCalculation != null ||
                        isRouteRecalculationInProgress)
    }

    /**
     * Guarda un destino recibido desde otro flujo y lo aplica cuando el mapa está listo.
     */
    fun setExternalDestination(lat: Double, lng: Double, name: String) {
        pendingExternalDestination = ExternalDestination(lat, lng, name)
        incomingDestinationHandled = false

        if (isFragmentViewAlive() && googleMap != null) {
            handleIncomingDestination()
        }
    }

    /**
     * Guarda un origen recibido desde otro flujo y lo aplica cuando el mapa está listo.
     */
    fun setExternalOrigin(lat: Double, lng: Double, name: String) {
        pendingExternalOrigin = ExternalRoutePoint(lat, lng, name)
        incomingOriginHandled = false

        if (isFragmentViewAlive() && googleMap != null) {
            handleIncomingOrigin()
        }
    }

    /**
     * Inicializa la pantalla y prepara sus datos principales.
     */
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        restoreRouteState(savedInstanceState)
        sensorManager = requireContext().getSystemService(Context.SENSOR_SERVICE) as SensorManager
        accelerometerSensor = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        magneticFieldSensor = sensorManager.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD)
    }

    /**
     * Guarda ruta y puntos seleccionados para recreaciones de la pantalla.
     */
    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)

        destination?.let { point ->
            outState.putBoolean(STATE_HAS_DESTINATION, true)
            outState.putDouble(STATE_DESTINATION_LAT, point.latitude)
            outState.putDouble(STATE_DESTINATION_LNG, point.longitude)
            outState.putString(STATE_DESTINATION_TITLE, destinationTitle)
        }

        selectedOrigin?.let { point ->
            outState.putBoolean(STATE_HAS_SELECTED_ORIGIN, true)
            outState.putDouble(STATE_SELECTED_ORIGIN_LAT, point.latitude)
            outState.putDouble(STATE_SELECTED_ORIGIN_LNG, point.longitude)
            outState.putString(STATE_SELECTED_ORIGIN_TITLE, selectedOriginTitle)
            outState.putBoolean(STATE_SELECTED_ORIGIN_MARKER_VISIBLE, selectedOriginMarkerVisible)
        }

        outState.putString(STATE_ROUTE_POLYLINE, currentRouteEncodedPolyline)
        outState.putSerializable(STATE_ROUTE_CALCULATION, currentRouteCalculation)
        outState.putBoolean(STATE_ROUTE_ACTIVE, routeActive)
        outState.putBoolean(STATE_ROUTE_DETAILS_EXPANDED, routeDetailsExpanded)
        outState.putBoolean(STATE_ROUTE_USES_MANUAL_ORIGIN, routeUsesManualOriginAsWaypoint)
        outState.putSerializable(STATE_LAST_ROUTE_DATA, viewModel.lastRouteData.value)
        outState.putInt(STATE_LAST_ROUTE_BATTERY, lastRouteBatteryPercent ?: -1)
        outState.putString(STATE_LAST_ROUTE_TYPE, lastRouteType?.name)
        outState.putBoolean(STATE_INCOMING_ORIGIN_HANDLED, incomingOriginHandled)
        outState.putBoolean(STATE_INCOMING_DESTINATION_HANDLED, incomingDestinationHandled)
    }

    /**
     * Recupera ruta y puntos guardados tras una recreacion del fragmento.
     */
    @Suppress("DEPRECATION")
    private fun restoreRouteState(savedInstanceState: Bundle?) {
        if (savedInstanceState == null) {
            return
        }

        if (savedInstanceState.getBoolean(STATE_HAS_DESTINATION, false)) {
            destination = LatLng(
                savedInstanceState.getDouble(STATE_DESTINATION_LAT),
                savedInstanceState.getDouble(STATE_DESTINATION_LNG)
            )
            destinationTitle = savedInstanceState.getString(STATE_DESTINATION_TITLE, "")
        }

        if (savedInstanceState.getBoolean(STATE_HAS_SELECTED_ORIGIN, false)) {
            selectedOrigin = LatLng(
                savedInstanceState.getDouble(STATE_SELECTED_ORIGIN_LAT),
                savedInstanceState.getDouble(STATE_SELECTED_ORIGIN_LNG)
            )
            selectedOriginTitle = savedInstanceState.getString(STATE_SELECTED_ORIGIN_TITLE, "")
            selectedOriginMarkerVisible =
                savedInstanceState.getBoolean(STATE_SELECTED_ORIGIN_MARKER_VISIBLE, true)
        }

        currentRouteEncodedPolyline = savedInstanceState.getString(STATE_ROUTE_POLYLINE)
        currentRouteCalculation =
            savedInstanceState.getSerializable(STATE_ROUTE_CALCULATION) as? RouteCalculation
        routeActive = savedInstanceState.getBoolean(STATE_ROUTE_ACTIVE, false)
        routeDetailsExpanded = savedInstanceState.getBoolean(STATE_ROUTE_DETAILS_EXPANDED, false)
        routeUsesManualOriginAsWaypoint =
            savedInstanceState.getBoolean(STATE_ROUTE_USES_MANUAL_ORIGIN, false)
        (savedInstanceState.getSerializable(STATE_LAST_ROUTE_DATA) as? RouteInfo)?.let { route ->
            viewModel.restoreLastRouteData(route)
        }
        incomingOriginHandled = savedInstanceState.getBoolean(STATE_INCOMING_ORIGIN_HANDLED, false)
        incomingDestinationHandled =
            savedInstanceState.getBoolean(STATE_INCOMING_DESTINATION_HANDLED, false)

        savedInstanceState.getInt(STATE_LAST_ROUTE_BATTERY, -1)
            .takeIf { it >= 0 }
            ?.let { lastRouteBatteryPercent = it }
        savedInstanceState.getString(STATE_LAST_ROUTE_TYPE)
            ?.let { typeName ->
                lastRouteType = RouteType.values().firstOrNull { it.name == typeName }
            }
    }

    /**
     * Infla el binding de la pantalla y devuelve su vista raiz.
     */
    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentMapBinding.inflate(inflater, container, false)
        return binding.root
    }

    /**
     * Configura listeners, observadores y datos iniciales de la vista.
     */
    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        placesClient = Places.createClient(requireContext())

        val mapFragment =
            childFragmentManager.findFragmentById(R.id.mapContainer) as SupportMapFragment
        mapFragment.getMapAsync(this)

        setupSearch()
        setupButtons()
        observeViewModel()

        restoreRouteUiAfterViewCreated()

        viewModel.loadInitialData(requireContext())

    }

    /**
     * Refresca datos o sensores al volver a mostrar la pantalla.
     */
    override fun onResume() {
        super.onResume()

        if (isFragmentViewAlive()) {
            if (!hasActiveRoute()) {
                viewModel.refreshCurrentVehicle()
            }

            startOrientationUpdates()

            if (googleMap != null) {
                startLocationUpdatesIfPossible()
            }
        }
    }

    /**
     * Refresca el vehículo activo al volver a mostrar la pestaña del mapa.
     */
    override fun onHiddenChanged(hidden: Boolean) {
        super.onHiddenChanged(hidden)

        if (!hidden && isFragmentViewAlive() && !hasActiveRoute()) {
            viewModel.refreshCurrentVehicle()
        }
    }

    /**
     * Detiene actualizaciones temporales al pausar la pantalla.
     */
    override fun onPause() {
        super.onPause()
        stopLocationUpdates()
        stopOrientationUpdates()
    }

    /**
     * Comprueba que el fragmento conserva una vista válida antes de usar el binding.
     */
    private fun isFragmentViewAlive(): Boolean {
        return _binding != null && isAdded && context != null && activity != null
    }

    /**
     * Configura los listeners de los botones principales del mapa.
     */
    private fun setupButtons() {
        binding.btnMyLocation.setOnClickListener {
            if (routeActive && !isPlanningFromManualOrigin()) {
                enableNavigationCameraFollow()
            }

            moveToUserLocation()
        }

        binding.btnSearchPlace.setOnClickListener {
            openExpandedSearchPanel()
        }

        binding.btnCloseExpandedSearch.setOnClickListener {
            closeExpandedSearchPanel()
        }

        binding.btnSwapOriginDestination.setOnClickListener {
            swapOriginDestination()
        }

        binding.btnUseMyLocationAsOrigin.setOnClickListener {
            useMyLocationAsOrigin()
        }
        binding.btnRouteThroughOrigin.setOnClickListener {
            showRouteThroughManualOriginDialog()
        }


        binding.btnCalculateRoute.setOnClickListener {
            if (isRouteCalculationInProgress) {
                cancelRouteCalculationByUser()
                return@setOnClickListener
            }

            showRouteDialog()
        }

        binding.cardActiveRouteControl.setOnClickListener {
            if (routeActive) {
                setRouteDetailsExpanded(!routeDetailsExpanded)
            }
        }

        binding.btnCancelRoute.setOnClickListener {
            cancelCurrentRoute(clearDestination = true, clearOrigin = true)
        }

        binding.btnSaveRoute.setOnClickListener {
            viewModel.saveCurrentRoute()
        }
    }

    /**
     * Configura los campos de búsqueda de origen y destino.
     */
    private fun setupSearch() {
        binding.etSearch.setOnClickListener {
            openExpandedSearchPanel()
        }

        binding.etSearch.setOnFocusChangeListener { _, hasFocus ->
            if (hasFocus) {
                openExpandedSearchPanel()
            }
        }

        binding.etSearch.setOnEditorActionListener { _, actionId, event ->
            val isSearchAction = actionId == EditorInfo.IME_ACTION_SEARCH
            val isEnterAction = event?.keyCode == KeyEvent.KEYCODE_ENTER &&
                    event.action == KeyEvent.ACTION_DOWN

            if (isSearchAction || isEnterAction) {
                openExpandedSearchPanel()
                true
            } else {
                false
            }
        }

        binding.etSearchOrigin.setOnFocusChangeListener { _, hasFocus ->
            if (hasFocus) {
                activeSearchTarget = SearchTarget.ORIGIN
                binding.layoutSearchSuggestions.visibility = View.GONE
            }
        }

        binding.etSearchDestination.setOnFocusChangeListener { _, hasFocus ->
            if (hasFocus) {
                activeSearchTarget = SearchTarget.DESTINATION
                binding.layoutSearchSuggestions.visibility = View.GONE
            }
        }

        binding.etSearchOrigin.setOnEditorActionListener { _, actionId, event ->
            val isSearchAction = actionId == EditorInfo.IME_ACTION_SEARCH
            val isEnterAction = event?.keyCode == KeyEvent.KEYCODE_ENTER &&
                    event.action == KeyEvent.ACTION_DOWN

            if (isSearchAction || isEnterAction) {
                activeSearchTarget = SearchTarget.ORIGIN
                performExpandedSearch()
                true
            } else {
                false
            }
        }

        binding.etSearchDestination.setOnEditorActionListener { _, actionId, event ->
            val isSearchAction = actionId == EditorInfo.IME_ACTION_SEARCH
            val isEnterAction = event?.keyCode == KeyEvent.KEYCODE_ENTER &&
                    event.action == KeyEvent.ACTION_DOWN

            if (isSearchAction || isEnterAction) {
                activeSearchTarget = SearchTarget.DESTINATION
                performExpandedSearch()
                true
            } else {
                false
            }
        }
        binding.etSearchOrigin.addTextChangedListener(
            createSearchTextWatcher(SearchTarget.ORIGIN)
        )

        binding.etSearchDestination.addTextChangedListener(
            createSearchTextWatcher(SearchTarget.DESTINATION)
        )
    }

    /**
     * Abre el panel ampliado para editar origen y destino.
     */
    private fun openExpandedSearchPanel() {
        if (!isFragmentViewAlive()) {
            return
        }

        fillExpandedSearchFields()
        updateRouteThroughOriginButtonVisibility()

        binding.cardCompactSearch.visibility = View.GONE
        binding.layoutMapInfoRow.visibility = View.GONE
        binding.cardExpandedSearch.visibility = View.VISIBLE

        binding.etSearchDestination.requestFocus()
    }

    /**
     * Cierra el panel ampliado y vuelve a la búsqueda compacta.
     */
    private fun closeExpandedSearchPanel() {
        if (!isFragmentViewAlive()) {
            return
        }

        binding.cardExpandedSearch.visibility = View.GONE
        binding.layoutSearchSuggestions.visibility = View.GONE
        binding.cardCompactSearch.visibility = View.VISIBLE
        binding.layoutMapInfoRow.visibility = View.VISIBLE

        binding.etSearch.clearFocus()
        binding.etSearchOrigin.clearFocus()
        binding.etSearchDestination.clearFocus()

        searchSuggestionsRunnable?.let {
            searchSuggestionsHandler.removeCallbacks(it)
        }
        searchSuggestionsRunnable = null
        hideSearchSuggestions()

        updateCompactSearchText()
    }

    /**
     * Muestra el botón de ruta por origen cuando hay origen manual y destino.
     */
    private fun updateRouteThroughOriginButtonVisibility() {
        if (!isFragmentViewAlive()) {
            return
        }

        val shouldShow = routeActive && isPlanningFromManualOrigin()

        binding.btnRouteThroughOrigin.visibility = if (shouldShow) {
            View.VISIBLE
        } else {
            View.GONE
        }
    }

    /**
     * Rellena los campos ampliados con origen y destino seleccionados.
     */
    private fun fillExpandedSearchFields() {
        if (!isFragmentViewAlive()) {
            return
        }

        suppressSearchTextWatcher = true

        binding.etSearchOrigin.setText(getRouteOriginTitle())

        binding.etSearchDestination.setText(
            destinationTitle.ifBlank {
                ""
            }
        )

        suppressSearchTextWatcher = false
    }

    /**
     * Sincroniza el campo compacto con el destino seleccionado.
     */
    private fun updateCompactSearchText() {
        if (!isFragmentViewAlive()) {
            return
        }

        binding.etSearch.setText(
            destinationTitle.ifBlank {
                ""
            }
        )
    }

    /**
     * Intercambia origen y destino y recalcula el estado visual del mapa.
     */
    private fun swapOriginDestination() {
        if (!isFragmentViewAlive()) {
            return
        }
        if (blockRoutePointChangeIfRouteActive()) {
            return
        }

        val oldDestination = destination

        if (oldDestination == null) {
            Toast.makeText(
                requireContext(),
                getString(R.string.select_origin_destination_first),
                Toast.LENGTH_SHORT
            ).show()
            return
        }

        val oldDestinationTitle = destinationTitle.ifBlank {
            getString(R.string.destination_default_name)
        }

        val oldOrigin = getRouteOrigin()

        if (oldOrigin == null) {
            Toast.makeText(
                requireContext(),
                getString(R.string.location_error),
                Toast.LENGTH_SHORT
            ).show()
            return
        }

        val oldOriginTitle = getRouteOriginTitle()

        if (oldDestinationTitle == getString(R.string.my_location_button)) {
            selectedOrigin = null
            selectedOriginTitle = ""
            selectedOriginMarkerVisible = false
        } else {
            selectedOrigin = oldDestination
            selectedOriginTitle = oldDestinationTitle
            selectedOriginMarkerVisible = true
        }

        destination = oldOrigin
        destinationTitle = oldOriginTitle

        cancelCurrentRoute(showMessage = false, resetCamera = false)
        redrawMap()
        fillExpandedSearchFields()
        updateCompactSearchText()
    }

    /**
     * Crea el observador que lanza sugerencias para origen o destino.
     */
    private fun createSearchTextWatcher(target: SearchTarget): TextWatcher {
        return object : TextWatcher {

            /**
             * Mantiene sin cambios el estado previo del campo de búsqueda.
             */
            override fun beforeTextChanged(
                s: CharSequence?,
                start: Int,
                count: Int,
                after: Int
            ) {
            }

            /**
             * Programa sugerencias mientras el usuario escribe una búsqueda.
             */
            override fun onTextChanged(
                s: CharSequence?,
                start: Int,
                before: Int,
                count: Int
            ) {
                if (suppressSearchTextWatcher) {
                    return
                }

                activeSearchTarget = target
                scheduleSearchSuggestions(
                    query = s?.toString().orEmpty().trim(),
                    target = target
                )
            }

            /**
             * Finaliza el ciclo de edición del campo sin acciones adicionales.
             */
            override fun afterTextChanged(s: Editable?) {
            }
        }
    }

    /**
     * Retrasa la consulta de sugerencias para evitar peticiones excesivas.
     */
    private fun scheduleSearchSuggestions(
        query: String,
        target: SearchTarget
    ) {
        searchSuggestionsRunnable?.let {
            searchSuggestionsHandler.removeCallbacks(it)
        }

        if (query.length < MIN_SEARCH_QUERY_LENGTH) {
            hideSearchSuggestions()
            return
        }

        val runnable = Runnable {
            searchPlaceForTarget(
                query = query,
                target = target
            )
        }

        searchSuggestionsRunnable = runnable
        searchSuggestionsHandler.postDelayed(
            runnable,
            SEARCH_SUGGESTIONS_DEBOUNCE_MS
        )
    }

    /**
     * Oculta la lista de sugerencias de búsqueda del mapa.
     */
    private fun hideSearchSuggestions() {
        if (!isFragmentViewAlive()) {
            return
        }

        binding.layoutSearchSuggestions.removeAllViews()
        binding.layoutSearchSuggestions.visibility = View.GONE
    }

    /**
     * Busca la ruta usando los campos ampliados de origen y destino.
     */
    private fun performExpandedSearch() {
        if (!isFragmentViewAlive()) {
            return
        }

        if (blockActionIfRouteIsCalculating()) {
            return
        }

        val query = when (activeSearchTarget) {
            SearchTarget.ORIGIN -> binding.etSearchOrigin.text.toString().trim()
            SearchTarget.DESTINATION -> binding.etSearchDestination.text.toString().trim()
        }

        if (query.length < MIN_SEARCH_QUERY_LENGTH) {
            Toast.makeText(
                requireContext(),
                getString(R.string.search_minimum_characters),
                Toast.LENGTH_SHORT
            ).show()
            return
        }

        searchPlaceForTarget(
            query = query,
            target = activeSearchTarget
        )
    }

    /**
     * Busca un destino desde el campo compacto del mapa.
     */
    private fun performSearch() {
        if (!isFragmentViewAlive()) return

        if (blockActionIfRouteIsCalculating()) {
            return
        }
        val query = binding.etSearch.text.toString().trim()

        if (query.isEmpty()) {
            Toast.makeText(
                requireContext(),
                getString(R.string.search_place_hint),
                Toast.LENGTH_SHORT
            ).show()
            return
        }

        searchPlaceForTarget(
            query = query,
            target = SearchTarget.DESTINATION
        )
    }

    /**
     * Consulta Places y aplica el resultado al origen o destino indicado.
     */
    private fun searchPlaceForTarget(
        query: String,
        target: SearchTarget
    ) {
        if (!isFragmentViewAlive()) return

        if (query.length < MIN_SEARCH_QUERY_LENGTH) {
            hideSearchSuggestions()
            return
        }

        latestSuggestionsQuery = query
        latestSuggestionsTarget = target

        val request = FindAutocompletePredictionsRequest.builder()
            .setQuery(query)
            .setSessionToken(getAutocompleteSessionToken(target))
            .build()

        placesClient.findAutocompletePredictions(request)
            .addOnSuccessListener { predictionsResponse ->
                if (!isFragmentViewAlive()) {
                    return@addOnSuccessListener
                }

                if (
                    latestSuggestionsQuery != query ||
                    latestSuggestionsTarget != target
                ) {
                    return@addOnSuccessListener
                }

                val predictions = predictionsResponse.autocompletePredictions

                if (predictions.isEmpty()) {
                    hideSearchSuggestions()
                    return@addOnSuccessListener
                }

                showSearchSuggestions(
                    predictions = predictions,
                    target = target
                )
            }
            .addOnFailureListener {
                if (!isFragmentViewAlive()) {
                    return@addOnFailureListener
                }

                Log.e("PLACES_SEARCH", "Error buscando sugerencias de Places", it)

                hideSearchSuggestions()

                Toast.makeText(
                    requireContext(),
                    getString(R.string.place_search_error),
                    Toast.LENGTH_SHORT
                ).show()
            }
    }

    /**
     * Muestra predicciones de Places para el campo de búsqueda activo.
     */
    private fun showSearchSuggestions(
        predictions: List<AutocompletePrediction>,
        target: SearchTarget
    ) {
        if (!isFragmentViewAlive()) {
            return
        }

        binding.layoutSearchSuggestions.removeAllViews()
        binding.layoutSearchSuggestions.visibility = View.VISIBLE

        predictions.take(MAX_SEARCH_SUGGESTIONS).forEach { prediction ->
            val primaryText = prediction.getPrimaryText(null).toString()
            val secondaryText = prediction.getSecondaryText(null).toString()
            val fullText = prediction.getFullText(null).toString()

            val suggestionView = TextView(requireContext()).apply {
                text = if (secondaryText.isBlank()) {
                    primaryText
                } else {
                    "$primaryText\n$secondaryText"
                }

                textSize = 14f
                setTextColor(Color.rgb(17, 17, 17))
                setPadding(10, 12, 10, 12)
                isClickable = true
                isFocusable = true

                setOnClickListener {
                    fetchSelectedPlace(
                        placeId = prediction.placeId,
                        fallbackTitle = primaryText.ifBlank { fullText },
                        target = target
                    )
                }
            }

            binding.layoutSearchSuggestions.addView(
                suggestionView,
                ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                )
            )

            val separator = View(requireContext()).apply {
                setBackgroundColor(Color.rgb(238, 242, 247))
            }

            binding.layoutSearchSuggestions.addView(
                separator,
                ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    1
                )
            )
        }
    }

    /**
     * Obtiene coordenadas y nombre del lugar elegido en las sugerencias.
     */
    private fun fetchSelectedPlace(
        placeId: String,
        fallbackTitle: String,
        target: SearchTarget
    ) {
        if (!isFragmentViewAlive()) {
            return
        }

        val fetchRequest = FetchPlaceRequest.builder(
            placeId,
            listOf(Place.Field.LOCATION, Place.Field.DISPLAY_NAME)
        )
            .setSessionToken(getAutocompleteSessionToken(target))
            .build()

        placesClient.fetchPlace(fetchRequest)
            .addOnSuccessListener { placeResponse ->
                if (!isFragmentViewAlive()) {
                    return@addOnSuccessListener
                }

                val place = placeResponse.place
                val location = place.location

                if (location == null) {
                    Toast.makeText(
                        requireContext(),
                        getString(R.string.place_without_location),
                        Toast.LENGTH_SHORT
                    ).show()
                    return@addOnSuccessListener
                }

                val placeTitle = place.displayName
                    ?: fallbackTitle.ifBlank {
                        when (target) {
                            SearchTarget.ORIGIN -> getString(R.string.map_selected_origin_name)
                            SearchTarget.DESTINATION -> getString(R.string.destination_default_name)
                        }
                    }

                resetAutocompleteSessionToken(target)

                applySelectedPlaceToTarget(
                    location = location,
                    title = placeTitle,
                    target = target
                )
            }
            .addOnFailureListener {
                if (!isFragmentViewAlive()) {
                    return@addOnFailureListener
                }

                Log.e("PLACES_SEARCH", "Error obteniendo detalle de lugar", it)

                resetAutocompleteSessionToken(target)

                Toast.makeText(
                    requireContext(),
                    getString(R.string.place_search_error),
                    Toast.LENGTH_SHORT
                ).show()
            }
    }

    /**
     * Asigna el lugar seleccionado como origen manual o destino.
     */
    private fun applySelectedPlaceToTarget(
        location: LatLng,
        title: String,
        target: SearchTarget
    ) {
        if (!isFragmentViewAlive()) {
            return
        }

        hideSearchSuggestions()

        if (blockRoutePointChangeIfRouteActive()) {
            return
        }

        when (target) {
            SearchTarget.ORIGIN -> {
                setManualOrigin(
                    latLng = location,
                    title = title
                )

                suppressSearchTextWatcher = true
                binding.etSearchOrigin.setText(title)
                suppressSearchTextWatcher = false

                activeSearchTarget = SearchTarget.DESTINATION
                binding.etSearchDestination.requestFocus()
            }

            SearchTarget.DESTINATION -> {
                destination = location
                destinationTitle = title

                cancelCurrentRoute(showMessage = false, resetCamera = false)
                redrawMap()

                googleMap?.animateCamera(
                    CameraUpdateFactory.newLatLngZoom(location, 14f)
                )

                suppressSearchTextWatcher = true
                binding.etSearchDestination.setText(destinationTitle)
                suppressSearchTextWatcher = false

                updateCompactSearchText()

                Toast.makeText(
                    requireContext(),
                    getString(
                        R.string.destination_selected_format,
                        destinationTitle
                    ),
                    Toast.LENGTH_SHORT
                ).show()

                closeExpandedSearchPanel()
            }
        }
    }

    /**
     * Obtiene o crea el token de sesión de autocompletado de Places.
     */
    private fun getAutocompleteSessionToken(
        target: SearchTarget
    ): AutocompleteSessionToken {
        return when (target) {
            SearchTarget.ORIGIN -> {
                val existingToken = originAutocompleteSessionToken
                if (existingToken != null) {
                    existingToken
                } else {
                    val newToken = AutocompleteSessionToken.newInstance()
                    originAutocompleteSessionToken = newToken
                    newToken
                }
            }

            SearchTarget.DESTINATION -> {
                val existingToken = destinationAutocompleteSessionToken
                if (existingToken != null) {
                    existingToken
                } else {
                    val newToken = AutocompleteSessionToken.newInstance()
                    destinationAutocompleteSessionToken = newToken
                    newToken
                }
            }
        }
    }

    /**
     * Reinicia el token de Places tras seleccionar origen o destino.
     */
    private fun resetAutocompleteSessionToken(target: SearchTarget) {
        when (target) {
            SearchTarget.ORIGIN -> originAutocompleteSessionToken = null
            SearchTarget.DESTINATION -> destinationAutocompleteSessionToken = null
        }
    }

    /**
     * Comprueba que hay vehículo, ubicación y destino antes de calcular ruta.
     */
    private fun canStartRouteCalculation(checkDebounce: Boolean = true): Boolean {
        if (!isFragmentViewAlive()) {
            return false
        }

        if (isRouteCalculationInProgress) {
            return false
        }
        if (hasActiveRoute()) {
            blockRoutePointChangeIfRouteActive()
            return false
        }

        if (routeActive) {
            clearRouteRuntimeState()
            setRouteActiveUi(false)
        }

        val now = System.currentTimeMillis()

        if (
            checkDebounce &&
            now - lastCalculateRouteClickTime < CALCULATE_ROUTE_CLICK_DEBOUNCE_MS
        ) {
            return false
        }

        if (checkDebounce) {
            lastCalculateRouteClickTime = now
        }
        return true
    }

    /**
     * Permite convertir una ruta con origen manual en ruta desde la ubicacion actual.
     */
    private fun canStartManualOriginWaypointRoute(): Boolean {
        if (!isFragmentViewAlive() || isRouteCalculationInProgress) {
            return false
        }

        if (!isPlanningFromManualOrigin()) {
            return canStartRouteCalculation()
        }

        val now = System.currentTimeMillis()
        if (now - lastCalculateRouteClickTime < CALCULATE_ROUTE_CLICK_DEBOUNCE_MS) {
            return false
        }

        lastCalculateRouteClickTime = now
        clearRouteRuntimeState()
        setRouteActiveUi(false)
        redrawMap()
        return true
    }

    /**
     * Bloquea acciones incompatibles mientras se calcula una ruta.
     */
    private fun blockActionIfRouteIsCalculating(): Boolean {
        return isRouteCalculationInProgress
    }

    /**
     * Evita cambiar origen o destino mientras una ruta sigue activa.
     */
    private fun blockRoutePointChangeIfRouteActive(): Boolean {
        if (!routeActive) {
            return false
        }

        if (isFragmentViewAlive()) {
            Toast.makeText(
                requireContext(),
                getString(R.string.route_cancel_before_new_destination),
                Toast.LENGTH_SHORT
            ).show()
        }

        return true
    }

    /**
     * Muestra el diálogo de progreso durante el cálculo de ruta.
     */
    private fun startRouteCalculationLoading(message: String) {
        Log.d(
            ROUTE_LOG_TAG,
            "Route loading started. message=$message, routeActive=$routeActive, routeCancelledByUser=$routeCancelledByUser"
        )
        isRouteCalculationInProgress = true

        currentRouteLoadingDialog?.dismiss()
        currentRouteLoadingDialog = null

        routeCalculationTimeoutHandler.removeCallbacks(routeCalculationTimeoutRunnable)

        if (!isFragmentViewAlive()) {
            return
        }

        binding.btnCalculateRoute.isEnabled = true
        binding.btnCalculateRoute.text = getString(R.string.route_calculating_button)

        if (routeActive) {
            binding.tvActiveRouteBottomSummary.text = getString(R.string.route_calculating_button)
        }

        routeCalculationTimeoutHandler.postDelayed(
            routeCalculationTimeoutRunnable,
            ROUTE_CALCULATION_TIMEOUT_MS
        )
    }

    /**
     * Cierra el diálogo de progreso del cálculo de ruta.
     */
    private fun finishRouteCalculationLoading() {
        Log.d(
            ROUTE_LOG_TAG,
            "Route loading finished. wasInProgress=$isRouteCalculationInProgress, routeActive=$routeActive, routeCancelledByUser=$routeCancelledByUser"
        )
        routeCalculationTimeoutHandler.removeCallbacks(routeCalculationTimeoutRunnable)

        isRouteCalculationInProgress = false
        lastCalculateRouteClickTime = 0L

        if (!isFragmentViewAlive()) {
            currentRouteLoadingDialog?.dismiss()
            currentRouteLoadingDialog = null
            return
        }

        currentRouteLoadingDialog?.dismiss()
        currentRouteLoadingDialog = null

        binding.btnCalculateRoute.isEnabled = true

        if (!routeActive) {
            binding.btnCalculateRoute.text = getString(R.string.calculate_route_action)
        }
    }

    /**
     * Decide si un mensaje del ViewModel debe cerrar la carga de ruta.
     */
    private fun shouldFinishRouteLoadingForMessage(message: MapUserMessage): Boolean {
        return when (message.type) {
            MapUserMessageType.NEUTRAL_TEMPERATURE_USED,
            MapUserMessageType.ROUTE_VIA_CHARGING_STATION_CALCULATED,
            MapUserMessageType.ROUTE_TO_CHARGING_STATION_CALCULATED,
            MapUserMessageType.PLACE_SAVED_SUCCESS,
            MapUserMessageType.ROUTE_SAVED_SUCCESS,
            MapUserMessageType.DIRECT_LOW_BATTERY_KEPT -> false

            else -> true
        }
    }

    /**
     * Devuelve el origen efectivo de la ruta: manual o ubicación actual.
     */
    private fun getRouteOrigin(): LatLng? {
        return selectedOrigin ?: currentLocation
    }

    /**
     * Devuelve el texto mostrado para el origen efectivo de la ruta.
     */
    private fun getRouteOriginTitle(): String {
        return selectedOriginTitle.ifBlank {
            getString(R.string.my_location_button)
        }
    }

    /**
     * Indica si el usuario ha seleccionado un origen manual.
     */
    private fun isUsingManualOrigin(): Boolean {
        return selectedOrigin != null
    }

    /**
     * Indica si la ruta actual parte de un origen manual.
     */
    private fun isPlanningFromManualOrigin(): Boolean {
        return isUsingManualOrigin() && !routeUsesManualOriginAsWaypoint
    }

    /**
     * Restablece la ubicación actual como origen de la ruta.
     */
    private fun useMyLocationAsOrigin() {
        if (!isFragmentViewAlive()) {
            return
        }
        if (blockRoutePointChangeIfRouteActive()) {
            return
        }

        selectedOrigin = null
        selectedOriginTitle = ""
        selectedOriginMarkerVisible = false

        searchSuggestionsRunnable?.let {
            searchSuggestionsHandler.removeCallbacks(it)
        }
        searchSuggestionsRunnable = null

        latestSuggestionsQuery = ""
        latestSuggestionsTarget = SearchTarget.DESTINATION

        resetAutocompleteSessionToken(SearchTarget.ORIGIN)
        hideSearchSuggestions()

        suppressSearchTextWatcher = true
        binding.etSearchOrigin.setText(getString(R.string.my_location_button))
        suppressSearchTextWatcher = false

        cancelCurrentRoute(showMessage = false, resetCamera = false)
        redrawMap()

        Toast.makeText(
            requireContext(),
            getString(R.string.origin_reset_to_my_location),
            Toast.LENGTH_SHORT
        ).show()
    }

    /**
     * Guarda una coordenada seleccionada como origen manual.
     */
    private fun setManualOrigin(latLng: LatLng, title: String) {
        if (!isFragmentViewAlive()) {
            return
        }
        if (blockRoutePointChangeIfRouteActive()) {
            return
        }

        routeCancelledByUser = false
        selectedOrigin = latLng
        selectedOriginTitle = title

        cancelCurrentRoute(showMessage = false, resetCamera = false)
        routeCancelledByUser = false
        selectedOriginMarkerVisible = true
        redrawMap()

        googleMap?.animateCamera(
            CameraUpdateFactory.newLatLngZoom(latLng, 14f)
        )

        Toast.makeText(
            requireContext(),
            getString(R.string.origin_selected_format, title),
            Toast.LENGTH_SHORT
        ).show()
    }

    /**
     * Muestra la confirmación para calcular ruta pasando por el origen manual.
     */
    private fun showRouteThroughManualOriginDialog() {
        if (!isFragmentViewAlive()) return

        if (!hasSelectedVehicle) {
            showNoVehicleSelectedDialog()
            return
        }

        val realOrigin = currentLocation
        val manualOrigin = selectedOrigin
        val dest = destination

        if (realOrigin == null) {
            Toast.makeText(
                requireContext(),
                getString(R.string.location_error),
                Toast.LENGTH_SHORT
            ).show()
            return
        }

        if (manualOrigin == null || dest == null) {
            Toast.makeText(
                requireContext(),
                getString(R.string.select_origin_destination_first),
                Toast.LENGTH_SHORT
            ).show()
            return
        }

        val dialogView = layoutInflater.inflate(R.layout.dialog_route_options, null)

        val etBattery = dialogView.findViewById<EditText>(R.id.etBatteryPercent)
        val spinner = dialogView.findViewById<Spinner>(R.id.spinnerRouteType)
        val tvClose = dialogView.findViewById<TextView>(R.id.tvCloseRouteOptionsDialog)
        val btnCancel = dialogView.findViewById<MaterialButton>(R.id.btnCancelRouteOptions)
        val btnConfirm = dialogView.findViewById<MaterialButton>(R.id.btnConfirmRouteOptions)

        val routeTypeAdapter = ArrayAdapter(
            requireContext(),
            R.layout.item_spinner_blue,
            listOf(
                getString(R.string.route_type_city),
                getString(R.string.route_type_mixed),
                getString(R.string.route_type_highway)
            )
        )

        routeTypeAdapter.setDropDownViewResource(R.layout.item_spinner_blue_dropdown)
        spinner.adapter = routeTypeAdapter

        etBattery.setText("100")

        val dialog = AlertDialog.Builder(requireContext())
            .setView(dialogView)
            .create()

        tvClose.setOnClickListener {
            dialog.dismiss()
        }

        btnCancel.setOnClickListener {
            dialog.dismiss()
        }

        btnConfirm.setOnClickListener {
            if (!isFragmentViewAlive()) {
                dialog.dismiss()
                return@setOnClickListener
            }

            val battery = etBattery.text.toString().toIntOrNull()

            if (battery == null || battery !in 1..100) {
                Toast.makeText(
                    requireContext(),
                    getString(R.string.invalid_battery_percent),
                    Toast.LENGTH_SHORT
                ).show()
                return@setOnClickListener
            }

            val type = when (spinner.selectedItemPosition) {
                0 -> RouteType.CITY
                1 -> RouteType.MIXED
                else -> RouteType.HIGHWAY
            }

            if (!canStartManualOriginWaypointRoute()) {
                return@setOnClickListener
            }

            lastRouteBatteryPercent = battery
            lastRouteType = type
            isRouteRecalculationInProgress = false
            routeUsesManualOriginAsWaypoint = true
            routeCancelledByUser = false

            dialog.dismiss()
            closeExpandedSearchPanel()

            startRouteCalculationLoading(
                getString(R.string.route_calculating_message)
            )

            viewModel.calculateRouteThroughManualOrigin(
                currentLat = realOrigin.latitude,
                currentLng = realOrigin.longitude,
                manualOriginLat = manualOrigin.latitude,
                manualOriginLng = manualOrigin.longitude,
                destLat = dest.latitude,
                destLng = dest.longitude,
                apiKey = BuildConfig.ROUTES_API_KEY,
                batteryPercent = battery,
                routeType = type,
                destinationName = destinationTitle.ifBlank {
                    getString(R.string.destination_default_name)
                },
                currentOriginFallbackName = getString(R.string.my_location_button),
                destinationFallbackName = getString(R.string.map_selected_destination_name)
            )
        }

        dialog.setOnShowListener {
            dialog.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        }

        dialog.show()
    }

    /**
     * Muestra el diálogo de batería y tipo de ruta antes de calcularla.
     */
    private fun showRouteDialog() {
        if (!isFragmentViewAlive()) return
        if (!hasSelectedVehicle) {
            showNoVehicleSelectedDialog()
            return
        }

        val origin = getRouteOrigin()
        val originTitle = getRouteOriginTitle()
        val dest = destination

        if (origin == null || dest == null) {
            Toast.makeText(
                requireContext(),
                getString(R.string.select_origin_destination_first),
                Toast.LENGTH_SHORT
            ).show()
            return
        }

        val dialogView = layoutInflater.inflate(R.layout.dialog_route_options, null)

        val tvBatteryLabel = dialogView.findViewById<TextView>(R.id.tvBatteryPercentLabel)
        val etBattery = dialogView.findViewById<EditText>(R.id.etBatteryPercent)
        val spinner = dialogView.findViewById<Spinner>(R.id.spinnerRouteType)
        val tvClose = dialogView.findViewById<TextView>(R.id.tvCloseRouteOptionsDialog)
        val btnCancel = dialogView.findViewById<MaterialButton>(R.id.btnCancelRouteOptions)
        val btnConfirm = dialogView.findViewById<MaterialButton>(R.id.btnConfirmRouteOptions)
        val usesManualOrigin = origin != currentLocation

        val routeTypeAdapter = ArrayAdapter(
            requireContext(),
            R.layout.item_spinner_blue,
            listOf(
                getString(R.string.route_type_city),
                getString(R.string.route_type_mixed),
                getString(R.string.route_type_highway)
            )
        )

        routeTypeAdapter.setDropDownViewResource(R.layout.item_spinner_blue_dropdown)
        spinner.adapter = routeTypeAdapter

        etBattery.setText("100")
        if (usesManualOrigin) {
            tvBatteryLabel.visibility = View.GONE
            etBattery.visibility = View.GONE
        }

        val dialog = AlertDialog.Builder(requireContext())
            .setView(dialogView)
            .create()

        tvClose.setOnClickListener {
            dialog.dismiss()
        }

        btnCancel.setOnClickListener {
            dialog.dismiss()
        }

        btnConfirm.setOnClickListener {
            if (!isFragmentViewAlive()) {
                dialog.dismiss()
                return@setOnClickListener
            }

            val battery = if (usesManualOrigin) {
                100
            } else {
                etBattery.text.toString().toIntOrNull()
            }

            if (battery == null || battery !in 1..100) {
                Toast.makeText(
                    requireContext(),
                    getString(R.string.invalid_battery_percent),
                    Toast.LENGTH_SHORT
                ).show()
                return@setOnClickListener
            }

            val type = when (spinner.selectedItemPosition) {
                0 -> RouteType.CITY
                1 -> RouteType.MIXED
                else -> RouteType.HIGHWAY
            }

            if (!canStartRouteCalculation()) {
                return@setOnClickListener
            }

            lastRouteBatteryPercent = battery
            lastRouteType = type
            isRouteRecalculationInProgress = false
            routeUsesManualOriginAsWaypoint = false
            routeCancelledByUser = false

            dialog.dismiss()

            startRouteCalculationLoading(
                getString(R.string.route_calculating_message)
            )

            viewModel.calculateRouteWithConditions(
                originLat = origin.latitude,
                originLng = origin.longitude,
                destLat = dest.latitude,
                destLng = dest.longitude,
                apiKey = BuildConfig.ROUTES_API_KEY,
                batteryPercent = battery,
                routeType = type,
                destinationName = destinationTitle.ifBlank {
                    getString(R.string.destination_default_name)
                },
                originFallbackName = originTitle,
                destinationFallbackName = getString(R.string.map_selected_destination_name)
            )
        }

        dialog.setOnShowListener {
            dialog.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        }

        dialog.show()
    }

    /**
     * Configura Google Maps, marcadores y carga inicial al estar disponible.
     */
    override fun onMapReady(map: GoogleMap) {
        if (!isFragmentViewAlive()) {
            return
        }

        googleMap = map

        map.uiSettings.isZoomControlsEnabled = true
        map.uiSettings.isCompassEnabled = true
        map.uiSettings.isMapToolbarEnabled = false
        map.uiSettings.isMyLocationButtonEnabled = false

        map.setOnCameraMoveStartedListener { reason ->
            if (
                routeActive &&
                !isPlanningFromManualOrigin() &&
                reason == GoogleMap.OnCameraMoveStartedListener.REASON_GESTURE
            ) {
                pauseNavigationCameraFollowTemporarily()
            }
        }

        map.setOnCameraIdleListener {
            updateChargingStationMarkerSizes()
        }

        map.setOnMarkerClickListener(OnMarkerClickListener { marker ->
            if (!isFragmentViewAlive()) {
                return@OnMarkerClickListener false
            }
            if (blockActionIfRouteIsCalculating()) {
                return@OnMarkerClickListener true
            }

            val stationId = marker.tag as? String

            if (stationId != null && stationMarkers.containsKey(stationId)) {
                val station = stationMarkers[stationId]
                if (station != null) {
                    showStationBottomSheet(station)
                    return@OnMarkerClickListener true
                }
            }

            marker.showInfoWindow()
            false
        })

        map.setOnMapLongClickListener { latLng ->
            if (!isFragmentViewAlive()) {
                return@setOnMapLongClickListener
            }

            if (blockActionIfRouteIsCalculating()) {
                return@setOnMapLongClickListener
            }

            showSavePlaceDialog(latLng)
        }

        if (hasLocationPermission()) {
            moveToUserLocation()
            startLocationUpdatesIfPossible()
        } else {
            locationPermissionLauncher.launch(Manifest.permission.ACCESS_FINE_LOCATION)
        }

        redrawMap()
        handleIncomingOrigin()
        handleIncomingDestination()
    }

    /**
     * Comprueba si la app tiene permiso de ubicación precisa.
     */
    private fun hasLocationPermission(): Boolean {
        val safeContext = context ?: return false

        return ContextCompat.checkSelfPermission(
            safeContext,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
    }

    /**
     * Centra el mapa en la ubicación actual del usuario.
     */
    @SuppressLint("MissingPermission")
    private fun moveToUserLocation() {
        if (!isFragmentViewAlive()) {
            return
        }

        if (!hasLocationPermission()) {
            locationPermissionLauncher.launch(Manifest.permission.ACCESS_FINE_LOCATION)
            return
        }

        val cancellationTokenSource = CancellationTokenSource()

        fusedLocationClient.getCurrentLocation(
            Priority.PRIORITY_HIGH_ACCURACY,
            cancellationTokenSource.token
        ).addOnSuccessListener { location ->
            if (!isFragmentViewAlive()) {
                return@addOnSuccessListener
            }

            if (location != null) {
                val latLng = LatLng(location.latitude, location.longitude)
                currentLocation = latLng

                updateUserMarkerFromLocation(location)
                updateCurrentTemperatureIfNeeded(latLng, force = true)

                if (routeActive && navigationCameraFollowEnabled) {
                    animateNavigationCamera(latLng)
                } else {
                    googleMap?.animateCamera(
                        CameraUpdateFactory.newLatLngZoom(latLng, NORMAL_MAP_ZOOM)
                    )
                }
            } else {
                Toast.makeText(
                    requireContext(),
                    getString(R.string.location_error),
                    Toast.LENGTH_SHORT
                ).show()
            }
        }.addOnFailureListener {
            if (!isFragmentViewAlive()) {
                return@addOnFailureListener
            }

            Toast.makeText(
                requireContext(),
                it.message ?: getString(R.string.location_error),
                Toast.LENGTH_SHORT
            ).show()
        }

        startLocationUpdatesIfPossible()
    }

    /**
     * Inicia actualizaciones de ubicación si hay permiso y no están activas.
     */
    @SuppressLint("MissingPermission")
    private fun startLocationUpdatesIfPossible() {
        if (!isFragmentViewAlive()) {
            return
        }

        if (!hasLocationPermission() || locationUpdatesRunning) {
            return
        }

        fusedLocationClient.requestLocationUpdates(
            locationRequest,
            locationCallback,
            Looper.getMainLooper()
        )

        locationUpdatesRunning = true
    }

    /**
     * Detiene las actualizaciones de ubicación del usuario.
     */
    private fun stopLocationUpdates() {
        if (!locationUpdatesRunning) {
            return
        }

        fusedLocationClient.removeLocationUpdates(locationCallback)
        locationUpdatesRunning = false
    }

    /**
     * Activa sensores para orientar el marcador del usuario.
     */
    private fun startOrientationUpdates() {
        if (!isFragmentViewAlive()) {
            return
        }

        if (orientationUpdatesRunning) {
            return
        }

        val accelerometer = accelerometerSensor
        val magnetometer = magneticFieldSensor

        if (accelerometer == null || magnetometer == null) {
            return
        }

        sensorManager.registerListener(
            this,
            accelerometer,
            SensorManager.SENSOR_DELAY_UI
        )

        sensorManager.registerListener(
            this,
            magnetometer,
            SensorManager.SENSOR_DELAY_UI
        )

        orientationUpdatesRunning = true
    }

    /**
     * Desactiva sensores de orientación cuando no son necesarios.
     */
    private fun stopOrientationUpdates() {
        if (!orientationUpdatesRunning) {
            return
        }

        sensorManager.unregisterListener(this)
        orientationUpdatesRunning = false
    }

    /**
     * Actualiza los valores de sensores usados para calcular el rumbo.
     */
    override fun onSensorChanged(event: SensorEvent) {
        if (!isFragmentViewAlive()) {
            return
        }

        when (event.sensor.type) {
            Sensor.TYPE_ACCELEROMETER -> {
                lastAccelerometerValues = event.values.clone()
            }

            Sensor.TYPE_MAGNETIC_FIELD -> {
                lastMagneticValues = event.values.clone()
            }
        }

        updateBearingFromSensors()
    }

    /**
     * Recibe cambios de precisión del sensor sin alterar el flujo del mapa.
     */
    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {
    }

    /**
     * Calcula el rumbo del usuario combinando acelerómetro y magnetómetro.
     */
    private fun updateBearingFromSensors() {
        if (!isFragmentViewAlive()) {
            return
        }

        val accelerometerValues = lastAccelerometerValues ?: return
        val magneticValues = lastMagneticValues ?: return

        val rotationMatrix = FloatArray(9)
        val inclinationMatrix = FloatArray(9)

        val success = SensorManager.getRotationMatrix(
            rotationMatrix,
            inclinationMatrix,
            accelerometerValues,
            magneticValues
        )

        if (!success) {
            return
        }

        val orientationValues = FloatArray(3)
        SensorManager.getOrientation(rotationMatrix, orientationValues)

        val azimuthRadians = orientationValues[0]
        var bearing = Math.toDegrees(azimuthRadians.toDouble()).toFloat()

        if (bearing < 0f) {
            bearing += 360f
        }

        updateBearingIfNeeded(bearing)
    }

    /**
     * Actualiza el marcador solo si el cambio de rumbo es relevante.
     */
    private fun updateBearingIfNeeded(newBearing: Float) {
        if (!isFragmentViewAlive()) {
            return
        }

        val smoothedBearing = smoothBearing(
            currentBearing = lastUserBearing,
            targetBearing = newBearing,
            factor = BEARING_SMOOTHING_FACTOR
        )

        val difference = bearingDifference(lastUserBearing, smoothedBearing)

        if (difference < MIN_BEARING_CHANGE_DEGREES) {
            return
        }

        lastUserBearing = smoothedBearing

        userLocationMarker?.rotation = lastUserBearing

        if (routeActive && navigationCameraFollowEnabled) {
            currentLocation?.let { location ->
                animateNavigationCameraThrottled(location)
            }
        }
    }

    /**
     * Suaviza la transición entre rumbos del marcador del usuario.
     */
    private fun smoothBearing(
        currentBearing: Float,
        targetBearing: Float,
        factor: Float
    ): Float {
        val difference = ((targetBearing - currentBearing + 540f) % 360f) - 180f
        return normalizeBearing(currentBearing + difference * factor)
    }

    /**
     * Normaliza el rumbo a un valor entre 0 y 360 grados.
     */
    private fun normalizeBearing(bearing: Float): Float {
        var normalized = bearing % 360f

        if (normalized < 0f) {
            normalized += 360f
        }

        return normalized
    }

    /**
     * Calcula la diferencia angular mínima entre dos rumbos.
     */
    private fun bearingDifference(oldBearing: Float, newBearing: Float): Float {
        val diff = abs(oldBearing - newBearing)
        return if (diff > 180f) {
            360f - diff
        } else {
            diff
        }
    }

    /**
     * Actualiza posición, temperatura y navegación con cada nueva ubicación.
     */
    private fun handleLocationUpdate(location: Location) {
        if (!isFragmentViewAlive()) {
            return
        }

        val latLng = LatLng(location.latitude, location.longitude)
        currentLocation = latLng

        updateUserMarkerFromLocation(location)
        updateCurrentTemperatureIfNeeded(latLng, force = false)

        if (routeActive && !isPlanningFromManualOrigin()) {
            if (hasArrivedToDestination(latLng)) {
                finishRouteBecauseArrived()
                return
            }

            if (navigationCameraFollowEnabled) {
                animateNavigationCamera(latLng)
            }

            checkRouteDeviationAndRecalculateIfNeeded(latLng)
        }
    }

    /**
     * Comprueba si el usuario está dentro del radio de llegada al destino.
     */
    private fun hasArrivedToDestination(userPosition: LatLng): Boolean {
        val destinationPosition = destination ?: return false

        val result = FloatArray(1)

        Location.distanceBetween(
            userPosition.latitude,
            userPosition.longitude,
            destinationPosition.latitude,
            destinationPosition.longitude,
            result
        )

        return result[0] <= DESTINATION_ARRIVAL_DISTANCE_METERS
    }

    /**
     * Finaliza la navegación activa al detectar llegada al destino.
     */
    private fun finishRouteBecauseArrived() {
        if (!isFragmentViewAlive()) {
            return
        }

        cancelCurrentRoute(
            showMessage = false,
            resetCamera = true,
            clearDestination = true,
            clearOrigin = true
        )

        Toast.makeText(
            requireContext(),
            getString(R.string.route_arrived_message),
            Toast.LENGTH_SHORT
        ).show()
    }

    /**
     * Activa el seguimiento automático de cámara durante la navegación.
     */
    private fun enableNavigationCameraFollow() {
        if (!isFragmentViewAlive()) {
            return
        }

        if (!routeActive) {
            return
        }

        if (isPlanningFromManualOrigin()) {
            return
        }

        navigationCameraFollowEnabled = true
        navigationCameraHandler.removeCallbacks(resumeNavigationCameraRunnable)

        currentLocation?.let { location ->
            animateNavigationCamera(location)
        }
    }

    /**
     * Pausa temporalmente el seguimiento de cámara tras interacción manual.
     */
    private fun pauseNavigationCameraFollowTemporarily() {
        if (!isFragmentViewAlive()) {
            return
        }

        navigationCameraFollowEnabled = false
        navigationCameraHandler.removeCallbacks(resumeNavigationCameraRunnable)
        navigationCameraHandler.postDelayed(
            resumeNavigationCameraRunnable,
            NAVIGATION_CAMERA_AUTO_RESUME_MS
        )
    }

    /**
     * Anima la cámara hacia la posición actual manteniendo orientación.
     */
    private fun animateNavigationCamera(position: LatLng) {
        if (!isFragmentViewAlive()) {
            return
        }

        val cameraPosition = CameraPosition.Builder()
            .target(position)
            .zoom(NAVIGATION_ZOOM)
            .bearing(lastUserBearing)
            .tilt(NAVIGATION_TILT)
            .build()

        googleMap?.animateCamera(
            CameraUpdateFactory.newCameraPosition(cameraPosition),
            CAMERA_ANIMATION_DURATION_MS,
            null
        )

        lastCameraBearingUpdateTime = System.currentTimeMillis()
    }

    /**
     * Limita la frecuencia de animaciones de cámara durante la navegación.
     */
    private fun animateNavigationCameraThrottled(position: LatLng) {
        if (!isFragmentViewAlive()) {
            return
        }

        val now = System.currentTimeMillis()

        if (now - lastCameraBearingUpdateTime < CAMERA_BEARING_UPDATE_INTERVAL_MS) {
            return
        }

        val currentCameraBearing = googleMap?.cameraPosition?.bearing ?: lastUserBearing
        val cameraDifference = bearingDifference(currentCameraBearing, lastUserBearing)

        if (cameraDifference < CAMERA_MIN_BEARING_CHANGE_DEGREES) {
            return
        }

        animateNavigationCamera(position)
    }

    /**
     * Sitúa la cámara para revisar una ruta con origen manual.
     */
    private fun moveCameraToManualOriginPlanningView() {
        if (!isFragmentViewAlive()) {
            return
        }

        val origin = selectedOrigin ?: return

        val cameraPosition = CameraPosition.Builder()
            .target(origin)
            .zoom(14f)
            .bearing(NORTH_BEARING)
            .tilt(TOP_DOWN_TILT)
            .build()

        googleMap?.animateCamera(
            CameraUpdateFactory.newCameraPosition(cameraPosition)
        )
    }

    /**
     * Devuelve la cámara al encuadre normal tras planificar la ruta.
     */
    private fun resetCameraToNormalView() {
        if (!isFragmentViewAlive()) {
            return
        }

        val target = currentLocation ?: destination ?: return

        val cameraPosition = CameraPosition.Builder()
            .target(target)
            .zoom(NORMAL_MAP_ZOOM)
            .bearing(NORTH_BEARING)
            .tilt(TOP_DOWN_TILT)
            .build()

        googleMap?.animateCamera(
            CameraUpdateFactory.newCameraPosition(cameraPosition)
        )
    }

    /**
     * Actualiza el marcador del usuario a partir de una ubicación Android.
     */
    private fun updateUserMarkerFromLocation(location: Location) {
        if (!isFragmentViewAlive()) {
            return
        }

        val latLng = LatLng(location.latitude, location.longitude)

        if (location.hasBearing() && !orientationUpdatesRunning) {
            lastUserBearing = location.bearing
        }

        updateUserLocationMarker(
            position = latLng,
            bearing = lastUserBearing
        )
    }

    /**
     * Dibuja o mueve el marcador del usuario con su rumbo actual.
     */
    private fun updateUserLocationMarker(position: LatLng, bearing: Float) {
        if (!isFragmentViewAlive()) {
            return
        }

        val map = googleMap ?: return

        if (userLocationMarker == null) {
            val icon = bitmapDescriptorFromVector(
                R.drawable.ic_user_navigation_arrow,
                targetWidth = 84,
                targetHeight = 84
            )

            val markerOptions = MarkerOptions()
                .position(position)
                .anchor(0.5f, 0.5f)
                .flat(true)
                .rotation(bearing)
                .zIndex(50f)
                .title(getString(R.string.my_location_button))

            if (icon != null) {
                markerOptions.icon(icon)
            }

            userLocationMarker = map.addMarker(markerOptions)
        } else {
            userLocationMarker?.position = position
            userLocationMarker?.rotation = bearing
        }
    }

    /**
     * Actualiza la temperatura local si ha caducado o se fuerza la consulta.
     */
    private fun updateCurrentTemperatureIfNeeded(latLng: LatLng, force: Boolean) {
        if (!isFragmentViewAlive()) {
            return
        }

        val now = System.currentTimeMillis()

        if (!force && now - lastTemperatureUpdateTime < TEMPERATURE_UPDATE_INTERVAL_MS) {
            return
        }

        lastTemperatureUpdateTime = now

        viewModel.loadCurrentLocationTemperature(
            lat = latLng.latitude,
            lng = latLng.longitude
        )
    }

    /**
     * Detecta desvíos de ruta y solicita un recálculo cuando procede.
     */
    private fun checkRouteDeviationAndRecalculateIfNeeded(userPosition: LatLng) {
        if (!isFragmentViewAlive()) {
            return
        }
        if (isPlanningFromManualOrigin() || routeUsesManualOriginAsWaypoint) {
            return
        }

        val encodedRoute = currentRouteEncodedPolyline ?: return
        val destinationPosition = destination ?: return
        val battery = lastRouteBatteryPercent ?: return
        val routeType = lastRouteType ?: return

        if (isRouteRecalculationInProgress) {
            return
        }

        val now = System.currentTimeMillis()

        if (now - lastRouteRecalculationTime < ROUTE_RECALCULATION_COOLDOWN_MS) {
            return
        }

        val routePoints = PolyUtil.decode(encodedRoute)

        if (routePoints.isEmpty()) {
            return
        }

        val isOnRoute = PolyUtil.isLocationOnPath(
            userPosition,
            routePoints,
            true,
            OFF_ROUTE_TOLERANCE_METERS
        )

        if (isOnRoute) {
            return
        }

        isRouteRecalculationInProgress = true
        lastRouteRecalculationTime = now
        routeCancelledByUser = false

        Toast.makeText(
            requireContext(),
            getString(R.string.route_recalculating_message),
            Toast.LENGTH_SHORT
        ).show()

        viewModel.calculateRouteWithConditions(
            originLat = userPosition.latitude,
            originLng = userPosition.longitude,
            destLat = destinationPosition.latitude,
            destLng = destinationPosition.longitude,
            apiKey = BuildConfig.ROUTES_API_KEY,
            batteryPercent = battery,
            routeType = routeType,
            destinationName = destinationTitle.ifBlank {
                getString(R.string.destination_default_name)
            },
            originFallbackName = getRouteOriginTitle(),
            destinationFallbackName = getString(R.string.map_selected_destination_name)
        )
    }

    /**
     * Limpia y vuelve a dibujar estaciones, origen, destino, usuario y ruta.
     */
    private fun redrawMap() {
        if (!isFragmentViewAlive()) {
            return
        }

        val map = googleMap ?: return

        temporarySavedPlaceMarker?.remove()
        temporarySavedPlaceMarker = null

        destinationMarker?.remove()
        destinationMarker = null

        selectedOriginMarker?.remove()
        selectedOriginMarker = null

        userLocationMarker?.remove()
        userLocationMarker = null

        map.clear()
        stationMarkers.clear()
        stationMapMarkers.clear()
        lastStationMarkerSize = null

        val stationIcon = getChargingStationIconForCurrentZoom()

        val stations = viewModel.chargingStations.value.orEmpty()

        stations.forEach { station ->
            if (station.latitud != 0.0 || station.longitud != 0.0) {
                val position = LatLng(station.latitud, station.longitud)

                val markerOptions = MarkerOptions()
                    .position(position)
                    .title(station.nombre)

                if (stationIcon != null) {
                    markerOptions.icon(stationIcon)
                }

                val marker = map.addMarker(markerOptions)
                marker?.tag = station.id
                stationMarkers[station.id] = station
                if (marker != null) {
                    stationMapMarkers[station.id] = marker
                }
            }
        }

        currentLocation?.let { location ->
            updateUserLocationMarker(
                position = location,
                bearing = lastUserBearing
            )
        }

        destination?.let { dest ->
            destinationMarker = map.addMarker(
                MarkerOptions()
                    .position(dest)
                    .title(destinationTitle.ifBlank { getString(R.string.destination_default_name) })
            )
        }
        selectedOrigin?.takeIf { selectedOriginMarkerVisible }?.let { origin ->
            selectedOriginMarker = map.addMarker(
                MarkerOptions()
                    .position(origin)
                    .title(selectedOriginTitle.ifBlank { getString(R.string.my_location_button) })
                    .icon(BitmapDescriptorFactory.defaultMarker(BitmapDescriptorFactory.HUE_AZURE))
            )
        }

        drawCurrentRouteIfNeeded()
    }

    /**
     * Actualiza el tamaño visual de los cargadores cuando cambia el zoom.
     */
    private fun updateChargingStationMarkerSizes() {
        if (!isFragmentViewAlive()) {
            return
        }

        val markerSize = getChargingStationMarkerSizeForCurrentZoom()

        if (lastStationMarkerSize == markerSize) {
            return
        }

        val stationIcon = getChargingStationIcon(markerSize) ?: return
        lastStationMarkerSize = markerSize

        stationMapMarkers.values.forEach { marker ->
            marker.setIcon(stationIcon)
        }
    }

    /**
     * Restaura la ruta activa al volver al mapa sin cancelar su estado.
     */
    private fun restoreRouteUiAfterViewCreated() {
        if (!isFragmentViewAlive()) {
            return
        }

        val calculation = currentRouteCalculation
        val hasDrawableRoute = currentRouteEncodedPolyline != null

        if (routeActive && hasDrawableRoute && calculation != null) {
            val wasExpanded = routeDetailsExpanded
            showRouteCalculation(calculation)
            setRouteDetailsExpanded(wasExpanded)
        } else if (routeActive && hasDrawableRoute) {
            setRouteActiveUi(true)
            setRouteDetailsExpanded(false)
            redrawMap()
        } else {
            clearRouteRuntimeState()
            setRouteActiveUi(false)
        }
    }

    /**
     * Obtiene el icono de cargador ajustado al zoom actual del mapa.
     */
    private fun getChargingStationIconForCurrentZoom(): BitmapDescriptor? {
        return getChargingStationIcon(getChargingStationMarkerSizeForCurrentZoom())
    }

    /**
     * Crea o reutiliza el icono de estación con el tamaño indicado.
     */
    private fun getChargingStationIcon(markerSize: Int): BitmapDescriptor? {
        stationIconCache[markerSize]?.let { cachedIcon ->
            return cachedIcon
        }

        val icon = bitmapDescriptorFromVector(
            vectorResId = R.drawable.iconoestacioncarga,
            targetWidth = markerSize,
            targetHeight = markerSize
        ) ?: return null

        stationIconCache[markerSize] = icon
        return icon
    }

    /**
     * Calcula el tamaño visual de los cargadores según el zoom.
     */
    private fun getChargingStationMarkerSizeForCurrentZoom(): Int {
        val zoom = googleMap?.cameraPosition?.zoom ?: NORMAL_MAP_ZOOM

        return when {
            zoom < 10f -> 64
            zoom < 13f -> 76
            zoom < 15f -> 92
            zoom < 17f -> 112
            zoom < 19f -> 132
            else -> 152
        }
    }

    /**
     * Dibuja la polilínea de la ruta activa si existe información disponible.
     */
    private fun drawCurrentRouteIfNeeded() {
        if (!isFragmentViewAlive()) {
            return
        }

        if (!routeActive && !isRouteRecalculationInProgress) {
            return
        }

        val encoded = currentRouteEncodedPolyline ?: return
        val points = PolyUtil.decode(encoded)

        googleMap?.addPolyline(
            PolylineOptions()
                .addAll(points)
                .width(12f)
                .color(Color.rgb(0, 107, 255))
                .zIndex(10f)
        )
    }

    /**
     * Convierte un recurso vectorial en icono utilizable por Google Maps.
     */
    private fun bitmapDescriptorFromVector(
        vectorResId: Int,
        targetWidth: Int = 72,
        targetHeight: Int = 72
    ): BitmapDescriptor? {
        val safeContext = context ?: return null

        if (!isFragmentViewAlive()) {
            return null
        }

        val drawable = ContextCompat.getDrawable(safeContext, vectorResId) ?: return null

        drawable.setBounds(0, 0, targetWidth, targetHeight)

        val bitmap: Bitmap = createBitmap(targetWidth, targetHeight)
        val canvas = Canvas(bitmap)
        drawable.draw(canvas)

        return BitmapDescriptorFactory.fromBitmap(bitmap)
    }

    /**
     * Muestra el formulario para guardar una coordenada del mapa como favorito.
     */
    private fun showSavePlaceDialog(latLng: LatLng) {

        if (blockActionIfRouteIsCalculating()) {
            return
        }

        temporarySavedPlaceMarker?.remove()

        temporarySavedPlaceMarker = googleMap?.addMarker(
            MarkerOptions()
                .position(latLng)
                .title(getString(R.string.selected_map_point_title))
        )

        val dialogView = layoutInflater.inflate(R.layout.dialog_save_place, null)

        val etName = dialogView.findViewById<EditText>(R.id.etSavedPlaceName)
        val spinnerType = dialogView.findViewById<Spinner>(R.id.spinnerSavedPlaceType)
        val tvClose = dialogView.findViewById<TextView>(R.id.tvCloseSavePlaceDialog)
        val btnUseAsDestination =
            dialogView.findViewById<MaterialButton>(R.id.btnUsePointAsDestination)
        val btnUseAsOrigin =
            dialogView.findViewById<MaterialButton>(R.id.btnUsePointAsOrigin)
        val btnConfirm = dialogView.findViewById<MaterialButton>(R.id.btnConfirmSavePlace)
        val btnCancel = dialogView.findViewById<MaterialButton>(R.id.btnCancelSavePlace)

        val typeLabels = listOf(
            getString(R.string.place_type_home),
            getString(R.string.place_type_work),
            getString(R.string.place_type_other)
        )

        val placeTypeAdapter = ArrayAdapter(
            requireContext(),
            R.layout.item_spinner_blue,
            typeLabels
        )

        placeTypeAdapter.setDropDownViewResource(R.layout.item_spinner_blue_dropdown)
        spinnerType.adapter = placeTypeAdapter

        val dialog = AlertDialog.Builder(requireContext())
            .setView(dialogView)
            .create()

        /**
         * Cierra el diálogo de favorito y elimina el marcador temporal.
         */
        fun closeDialogAndRemoveTemporaryMarker() {
            temporarySavedPlaceMarker?.remove()
            temporarySavedPlaceMarker = null
            dialog.dismiss()
        }

        tvClose.setOnClickListener {
            closeDialogAndRemoveTemporaryMarker()
        }

        btnCancel.setOnClickListener {
            closeDialogAndRemoveTemporaryMarker()
        }

        btnUseAsDestination.setOnClickListener {
            if (!isFragmentViewAlive()) {
                dialog.dismiss()
                return@setOnClickListener
            }

            if (blockActionIfRouteIsCalculating()) {
                return@setOnClickListener
            }
            if (blockRoutePointChangeIfRouteActive()) {
                return@setOnClickListener
            }

            destination = latLng
            destinationTitle = getString(R.string.map_selected_destination_name)

            temporarySavedPlaceMarker?.remove()
            temporarySavedPlaceMarker = null

            cancelCurrentRoute(showMessage = false, resetCamera = false)
            redrawMap()

            googleMap?.animateCamera(
                CameraUpdateFactory.newLatLngZoom(latLng, 14f)
            )

            Toast.makeText(
                requireContext(),
                getString(R.string.destination_selected_format, destinationTitle),
                Toast.LENGTH_SHORT
            ).show()

            dialog.dismiss()
        }
        btnUseAsOrigin.setOnClickListener {
            if (!isFragmentViewAlive()) {
                dialog.dismiss()
                return@setOnClickListener
            }

            if (blockActionIfRouteIsCalculating()) {
                return@setOnClickListener
            }
            if (blockRoutePointChangeIfRouteActive()) {
                return@setOnClickListener
            }

            val title = getString(R.string.map_selected_origin_name)

            temporarySavedPlaceMarker?.remove()
            temporarySavedPlaceMarker = null

            setManualOrigin(latLng, title)

            dialog.dismiss()
        }

        btnConfirm.setOnClickListener {
            if (!isFragmentViewAlive()) {
                dialog.dismiss()
                return@setOnClickListener
            }

            val name = etName.text.toString().trim()

            if (name.isBlank()) {
                etName.error = getString(R.string.saved_place_empty_name)
                return@setOnClickListener
            }

            val type = when (spinnerType.selectedItemPosition) {
                0 -> "HOME"
                1 -> "WORK"
                else -> "OTHER"
            }

            viewModel.savePlaceFromMap(
                name = name,
                type = type,
                latitude = latLng.latitude,
                longitude = latLng.longitude
            )

            temporarySavedPlaceMarker?.title = name
            temporarySavedPlaceMarker?.showInfoWindow()

            dialog.dismiss()
        }

        dialog.setOnCancelListener {
            temporarySavedPlaceMarker?.remove()
            temporarySavedPlaceMarker = null
        }

        dialog.setOnShowListener {
            dialog.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        }

        dialog.show()
    }

    /**
     * Muestra la ficha inferior de una estación de carga seleccionada.
     */
    private fun showStationBottomSheet(station: ChargingStation) {
        if (!isFragmentViewAlive()) {
            return
        }

        if (blockActionIfRouteIsCalculating()) {
            return
        }
        currentStationBottomSheet?.dismiss()
        currentStationBottomSheet = null

        val dialog = BottomSheetDialog(requireContext())
        currentStationBottomSheet = dialog

        val sheetBinding = StationBottomSheetBinding.inflate(layoutInflater)

        sheetBinding.tvStationName.text = station.nombre
        sheetBinding.tvStationAddress.text = station.direccion
        sheetBinding.tvStationOperator.text =
            getString(R.string.station_operator_format, station.operador)

        sheetBinding.tvStationConnectors.text =
            getString(R.string.station_connector_format, station.tipoConector.joinToString(", "))

        sheetBinding.tvStationPoints.text =
            if (station.numeroPuntosCarga != null) {
                getString(R.string.station_points_format, station.numeroPuntosCarga)
            } else {
                getString(R.string.station_points_unknown)
            }

        sheetBinding.btnUseAsDestination.setOnClickListener {
            if (!isFragmentViewAlive()) {
                dialog.dismiss()
                return@setOnClickListener
            }

            if (blockActionIfRouteIsCalculating()) {
                return@setOnClickListener
            }
            if (blockRoutePointChangeIfRouteActive()) {
                return@setOnClickListener
            }

            destination = LatLng(station.latitud, station.longitud)
            destinationTitle = station.nombre
            updateCompactSearchText()

            cancelCurrentRoute(showMessage = false, resetCamera = false)
            redrawMap()

            googleMap?.animateCamera(
                CameraUpdateFactory.newLatLngZoom(destination!!, 14f)
            )

            Toast.makeText(
                requireContext(),
                getString(R.string.station_selected_as_destination, station.nombre),
                Toast.LENGTH_SHORT
            ).show()

            dialog.dismiss()
        }

        sheetBinding.btnUseAsOrigin.setOnClickListener {
            if (!isFragmentViewAlive()) {
                dialog.dismiss()
                return@setOnClickListener
            }

            if (blockActionIfRouteIsCalculating()) {
                return@setOnClickListener
            }
            if (blockRoutePointChangeIfRouteActive()) {
                return@setOnClickListener
            }

            val origin = LatLng(station.latitud, station.longitud)

            setManualOrigin(
                latLng = origin,
                title = station.nombre
            )

            dialog.dismiss()
        }

        dialog.setOnDismissListener {
            if (currentStationBottomSheet == dialog) {
                currentStationBottomSheet = null
            }
        }

        dialog.setContentView(sheetBinding.root)
        dialog.show()
    }

    /**
     * Observa los LiveData del ViewModel y actualiza la pantalla.
     */
    private fun observeViewModel() {
        viewModel.currentVehicle.observe(viewLifecycleOwner) { vehicle ->
            if (!isFragmentViewAlive()) {
                return@observe
            }

            hasSelectedVehicle = vehicle != null

            if (vehicle == null) {
                binding.tvVehicleSummary.text = getString(R.string.no_vehicle_selected)
            } else {
                val vehicleName = vehicle.nombreVisible.ifBlank {
                    "${vehicle.marca} ${vehicle.modelo}".trim()
                }

                binding.tvVehicleSummary.text = vehicleName.ifBlank {
                    getString(R.string.no_vehicle_selected)
                }
            }
        }

        viewModel.currentLocationTemperature.observe(viewLifecycleOwner) { temperature ->
            if (!isFragmentViewAlive()) {
                return@observe
            }

            binding.tvCurrentTemperature.text =
                if (temperature == null) {
                    getString(R.string.temperature_loading)
                } else {
                    getString(R.string.temperature_short_format, temperature)
                }
        }

        viewModel.chargingStations.observe(viewLifecycleOwner) {
            if (!isFragmentViewAlive()) {
                return@observe
            }

            redrawMap()
        }

        viewModel.routePolyline.observe(viewLifecycleOwner) { event ->
            val encoded = event.getContentIfNotHandled() ?: return@observe

            if (!isFragmentViewAlive()) {
                return@observe
            }

            if (routeCancelledByUser) {
                Log.w(
                    ROUTE_LOG_TAG,
                    "Route polyline ignored because routeCancelledByUser=true. encodedIsBlank=${encoded.isBlank()}"
                )
                return@observe
            }

            Log.d(
                ROUTE_LOG_TAG,
                "Route polyline received by UI. encodedLength=${encoded.length}"
            )
            currentRouteEncodedPolyline = encoded
            redrawMap()
        }

        viewModel.routeCalculation.observe(viewLifecycleOwner) { event ->
            val calculation = event.getContentIfNotHandled() ?: return@observe

            if (!isFragmentViewAlive()) {
                return@observe
            }

            if (routeCancelledByUser) {
                Log.w(
                    ROUTE_LOG_TAG,
                    "Route calculation received but ignored because routeCancelledByUser=true. mode=${calculation.routeResultMode}, distanceKm=${calculation.distanceKm}"
                )
                isRouteRecalculationInProgress = false
                finishRouteCalculationLoading()
                return@observe
            }

            Log.d(
                ROUTE_LOG_TAG,
                "Route calculation received by UI. mode=${calculation.routeResultMode}, distanceKm=${calculation.distanceKm}, durationMin=${calculation.durationMin}, arrivalBattery=${calculation.estimatedArrivalBatteryPercent}"
            )
            isRouteRecalculationInProgress = false
            finishRouteCalculationLoading()

            if (calculation.routeResultMode == RouteResultMode.DIRECT_LOW_BATTERY) {
                currentRouteCalculation = calculation
                routeActive = false
                setRouteActiveUi(false)
                binding.cardRouteInfo.visibility = View.GONE
                binding.tvActiveRouteBottomSummary.text =
                    getString(R.string.route_summary_placeholder)
                redrawMap()
                return@observe
            }

            showRouteCalculation(calculation)
        }

        viewModel.insufficientBatteryInfo.observe(viewLifecycleOwner) { event ->
            val info = event.getContentIfNotHandled() ?: return@observe

            if (!isFragmentViewAlive()) {
                return@observe
            }

            finishRouteCalculationLoading()

            if (!routeCancelledByUser) {
                Log.w(
                    ROUTE_LOG_TAG,
                    "Insufficient battery received by UI. arrivalBattery=${info.estimatedArrivalBatteryPercent}, reserve=${info.reserveBatteryPercent}, distanceKm=${info.distanceKm}, estimatedRangeKm=${info.estimatedRangeKm}"
                )
                showInsufficientBatteryDialog(info)
            } else {
                Log.w(
                    ROUTE_LOG_TAG,
                    "Insufficient battery ignored because routeCancelledByUser=true. arrivalBattery=${info.estimatedArrivalBatteryPercent}, reserve=${info.reserveBatteryPercent}"
                )
            }
        }

        viewModel.routePlanningFailed.observe(viewLifecycleOwner) { event ->
            val failure = event.getContentIfNotHandled() ?: return@observe

            if (!isFragmentViewAlive()) {
                return@observe
            }

            finishRouteCalculationLoading()
            Log.e(
                ROUTE_LOG_TAG,
                "Route planning failure received by UI. failure=$failure"
            )

            cancelCurrentRoute(
                showMessage = false,
                resetCamera = true
            )

            showRouteNotViableDialog(failure)
        }

        viewModel.message.observe(viewLifecycleOwner) { event ->
            val message = event.getContentIfNotHandled() ?: return@observe

            if (!isFragmentViewAlive()) {
                return@observe
            }

            Toast.makeText(
                requireContext(),
                getMapUserMessageText(message),
                Toast.LENGTH_SHORT
            ).show()
            Log.d(
                ROUTE_LOG_TAG,
                "Route-related message received by UI. type=${message.type}, value=${message.value}, finishesLoading=${isRouteCalculationInProgress && shouldFinishRouteLoadingForMessage(message)}"
            )

            isRouteRecalculationInProgress = false

            if (message.type == MapUserMessageType.DIRECT_LOW_BATTERY_KEPT) {
                currentRouteCalculation?.let { calculation ->
                    showRouteCalculation(calculation)
                }
            }

            if (isRouteCalculationInProgress && shouldFinishRouteLoadingForMessage(message)) {
                finishRouteCalculationLoading()
            }
        }
    }

    /**
     * Convierte mensajes del mapa en textos visibles para el usuario.
     */
    private fun getMapUserMessageText(message: MapUserMessage): String {
        return when (message.type) {
            MapUserMessageType.NO_VEHICLE_SELECTED ->
                getString(R.string.map_message_no_vehicle_selected)

            MapUserMessageType.NEUTRAL_TEMPERATURE_USED ->
                getString(R.string.map_message_neutral_temperature_used)

            MapUserMessageType.ROUTE_CALCULATION_ERROR ->
                getString(R.string.map_message_route_calculation_error)

            MapUserMessageType.DIRECT_LOW_BATTERY_KEPT ->
                getString(R.string.map_message_direct_low_battery_kept)

            MapUserMessageType.NO_PENDING_ROUTE ->
                getString(R.string.map_message_no_pending_route)

            MapUserMessageType.ROUTE_VIA_CHARGING_STATION_CALCULATED ->
                getString(
                    R.string.map_message_route_via_charging_station_calculated,
                    message.value.orEmpty()
                )

            MapUserMessageType.CHARGING_STATION_SEARCH_ERROR ->
                getString(R.string.map_message_charging_station_search_error)

            MapUserMessageType.ROUTE_TO_CHARGING_STATION_CALCULATED ->
                getString(
                    R.string.map_message_route_to_charging_station_calculated,
                    message.value.orEmpty()
                )

            MapUserMessageType.ROUTE_TO_STATION_ERROR ->
                getString(R.string.map_message_route_to_station_error)

            MapUserMessageType.CHARGING_STATIONS_LOAD_ERROR ->
                getString(R.string.map_message_charging_stations_load_error)

            MapUserMessageType.CURRENT_VEHICLE_LOAD_ERROR ->
                getString(R.string.map_message_current_vehicle_load_error)

            MapUserMessageType.PLACE_SAVED_SUCCESS ->
                getString(R.string.map_message_place_saved_success)

            MapUserMessageType.PLACE_SAVE_ERROR ->
                getString(R.string.map_message_place_save_error)

            MapUserMessageType.NO_CURRENT_ROUTE_TO_SAVE ->
                getString(R.string.map_message_no_current_route_to_save)

            MapUserMessageType.ROUTE_SAVED_SUCCESS ->
                getString(R.string.map_message_route_saved_success)

            MapUserMessageType.ROUTE_SAVE_ERROR ->
                getString(R.string.map_message_route_save_error)
        }
    }

    /**
     * Convierte errores de planificación en mensajes claros para el usuario.
     */
    private fun getRoutePlanningFailureText(failure: RoutePlanningFailure): String {
        return when (failure) {
            RoutePlanningFailure.NO_VIABLE_CHARGING_ROUTE ->
                getString(R.string.route_not_viable_message)

            RoutePlanningFailure.NO_REACHABLE_STATION ->
                getString(R.string.route_no_reachable_station_message)
        }
    }

    /**
     * Muestra el aviso de ruta no viable con el motivo calculado.
     */
    private fun showRouteNotViableDialog(failure: RoutePlanningFailure) {
        if (!isFragmentViewAlive()) {
            return
        }

        val dialogView = layoutInflater.inflate(R.layout.dialog_route_not_viable, null)

        val tvClose = dialogView.findViewById<TextView>(R.id.tvCloseRouteNotViableDialog)
        val tvMessage = dialogView.findViewById<TextView>(R.id.tvRouteNotViableMessage)
        val btnClose = dialogView.findViewById<MaterialButton>(R.id.btnCloseRouteNotViableDialog)

        tvMessage.text = getRoutePlanningFailureText(failure)

        val dialog = AlertDialog.Builder(requireContext())
            .setView(dialogView)
            .create()

        tvClose.setOnClickListener {
            dialog.dismiss()
        }

        btnClose.setOnClickListener {
            dialog.dismiss()
        }

        dialog.setOnShowListener {
            dialog.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        }

        dialog.show()
    }

    /**
     * Muestra alternativas cuando la batería no alcanza para completar la ruta.
     */
    private fun showInsufficientBatteryDialog(info: InsufficientBatteryInfo) {
        val dialogView = layoutInflater.inflate(R.layout.dialog_insufficient_battery, null)

        val tvClose = dialogView.findViewById<TextView>(R.id.tvCloseInsufficientBatteryDialog)
        val tvMessage = dialogView.findViewById<TextView>(R.id.tvInsufficientBatteryMessage)
        val btnFindChargingStation =
            dialogView.findViewById<MaterialButton>(R.id.btnFindChargingStation)
        val btnNearestReachableStation =
            dialogView.findViewById<MaterialButton>(R.id.btnNearestReachableStation)
        val btnContinueAnyway =
            dialogView.findViewById<MaterialButton>(R.id.btnContinueAnyway)

        tvMessage.text = getString(
            R.string.insufficient_battery_message,
            info.estimatedArrivalBatteryPercent,
            info.reserveBatteryPercent,
            info.distanceKm,
            info.estimatedRangeKm
        )

        val dialog = AlertDialog.Builder(requireContext())
            .setView(dialogView)
            .create()

        tvClose.setOnClickListener {
            dialog.dismiss()
        }

        btnFindChargingStation.setOnClickListener {
            if (!canStartRouteCalculation(checkDebounce = false)) {
                return@setOnClickListener
            }

            dialog.dismiss()

            startRouteCalculationLoading(
                getString(R.string.route_calculating_charging_station_message)
            )

            viewModel.calculateRouteViaBestChargingStation()
        }

        btnNearestReachableStation.setOnClickListener {
            if (!canStartRouteCalculation(checkDebounce = false)) {
                return@setOnClickListener
            }

            dialog.dismiss()

            startRouteCalculationLoading(
                getString(R.string.route_calculating_nearest_station_message)
            )

            viewModel.calculateRouteToNearestReachableStation()
        }


        btnContinueAnyway.setOnClickListener {
            dialog.dismiss()
            viewModel.keepDirectRouteDespiteLowBattery()
        }

        dialog.setOnShowListener {
            dialog.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        }

        dialog.show()
    }

    /**
     * Representa distancia, duración, batería y paradas de la ruta calculada.
     */
    private fun showRouteCalculation(calculation: RouteCalculation) {
        if (!isFragmentViewAlive()) {
            return
        }

        currentRouteCalculation = calculation
        applyRouteActiveDestination(calculation)

        setRouteActiveUi(true)
        setRouteDetailsExpanded(false)

        if (isPlanningFromManualOrigin()) {
            navigationCameraFollowEnabled = false
            moveCameraToManualOriginPlanningView()
        } else {
            enableNavigationCameraFollow()
        }

        val effectiveDuration = calculation.totalDurationWithChargingMin ?: calculation.durationMin
        val arrivalTime = formatArrivalTime(effectiveDuration)

        val summaryText = getString(
            R.string.route_summary_collapsed,
            calculation.distanceKm,
            formatDuration(effectiveDuration),
            calculation.estimatedArrivalBatteryPercent,
            arrivalTime
        )

        binding.tvActiveRouteBottomSummary.text = summaryText

        binding.tvDistanceDuration.text = when (calculation.routeResultMode) {
            RouteResultMode.VIA_CHARGING_STATION -> {
                getString(
                    R.string.route_info_with_charge_format,
                    calculation.distanceKm,
                    calculation.durationMin,
                    calculation.estimatedChargingMinutes ?: 0,
                    calculation.totalDurationWithChargingMin ?: calculation.durationMin
                )
            }

            else -> {
                getString(
                    R.string.route_info_format,
                    calculation.distanceKm,
                    calculation.durationMin
                )
            }
        }

        binding.tvTemperatureValue.text = getString(
            R.string.temperature_info_format,
            calculation.originTemperature,
            calculation.destinationTemperature,
            calculation.averageTemperature
        )

        binding.tvAdjustedConsumptionValue.text = getString(
            R.string.adjusted_consumption_format,
            calculation.adjustedConsumption
        )

        binding.tvEstimatedRangeValue.text = when (calculation.routeResultMode) {
            RouteResultMode.VIA_CHARGING_STATION -> {
                getString(
                    R.string.charging_station_route_summary_format,
                    calculation.chargingStationName.orEmpty(),
                    calculation.batteryAtStationPercent ?: 0,
                    calculation.targetBatteryAfterChargePercent ?: 0
                )
            }

            RouteResultMode.TO_CHARGING_STATION -> {
                getString(
                    R.string.route_to_station_summary_format,
                    calculation.chargingStationName.orEmpty()
                )
            }

            else -> {
                getString(
                    R.string.estimated_range_format,
                    calculation.estimatedRangeKm
                )
            }
        }

        binding.tvArrivalBatteryValue.text = getString(
            R.string.arrival_battery_with_reserve_format,
            calculation.estimatedArrivalBatteryPercent,
            calculation.reserveBatteryPercent
        )

        redrawMap()
    }

    /**
     * Actualiza el destino visible cuando la ruta termina en una estación.
     */
    private fun applyRouteActiveDestination(calculation: RouteCalculation) {
        if (calculation.routeResultMode != RouteResultMode.TO_CHARGING_STATION) {
            return
        }

        val activeLat = calculation.activeDestinationLat
        val activeLng = calculation.activeDestinationLng

        if (activeLat == null || activeLng == null) {
            Log.w(
                ROUTE_LOG_TAG,
                "Route to charging station received without active destination coordinates. destination remains unchanged."
            )
            return
        }

        destination = LatLng(activeLat, activeLng)
        destinationTitle = calculation.activeDestinationTitle
            ?: calculation.chargingStationName
                    ?: getString(R.string.destination_default_name)

        suppressSearchTextWatcher = true
        binding.etSearchDestination.setText(destinationTitle)
        suppressSearchTextWatcher = false
        updateCompactSearchText()
        redrawMap()

        Log.d(
            ROUTE_LOG_TAG,
            "Route active destination replaced with charging station. title=$destinationTitle, lat=$activeLat, lng=$activeLng"
        )
    }

    /**
     * Cancela un cálculo de ruta que supera el tiempo máximo permitido.
     */
    private fun cancelRouteCalculationByTimeout() {
        if (!isFragmentViewAlive()) {
            Log.e(
                ROUTE_LOG_TAG,
                "Route calculation timeout fired while fragment view is not alive. Cancelling ViewModel calculation."
            )
            viewModel.cancelRouteCalculation()
            isRouteCalculationInProgress = false
            lastCalculateRouteClickTime = 0L
            return
        }

        Log.e(
            ROUTE_LOG_TAG,
            "Route calculation timeout fired after ${ROUTE_CALCULATION_TIMEOUT_MS}ms. Cancelling current route from UI."
        )
        cancelCurrentRoute(
            showMessage = false,
            resetCamera = false,
            clearDestination = true,
            clearOrigin = true
        )

        Toast.makeText(
            requireContext(),
            getString(R.string.route_services_connection_error),
            Toast.LENGTH_LONG
        ).show()
    }

    /**
     * Ajusta controles y paneles según haya una ruta activa o no.
     */
    private fun setRouteActiveUi(active: Boolean) {
        if (!isFragmentViewAlive()) {
            routeActive = active
            return
        }

        routeActive = active

        binding.btnCalculateRoute.visibility = if (active) {
            View.GONE
        } else {
            View.VISIBLE
        }

        binding.cardActiveRouteControl.visibility = if (active) {
            View.VISIBLE
        } else {
            View.GONE
        }

        if (!active) {
            binding.cardRouteInfo.visibility = View.GONE
        }
        updateRouteThroughOriginButtonVisibility()
    }

    /**
     * Limpia solo los datos internos que identifican una ruta en curso.
     */
    private fun clearRouteRuntimeState() {
        currentRouteEncodedPolyline = null
        currentRouteCalculation = null
        routeActive = false
        routeUsesManualOriginAsWaypoint = false
        navigationCameraFollowEnabled = false
        navigationCameraHandler.removeCallbacks(resumeNavigationCameraRunnable)
        isRouteRecalculationInProgress = false
        lastRouteBatteryPercent = null
        lastRouteType = null
    }

    /**
     * Cancela la ruta activa y limpia estado de navegacion y dibujo.
     */
    private fun cancelCurrentRoute(
        showMessage: Boolean = true,
        resetCamera: Boolean = true,
        clearDestination: Boolean = false,
        clearOrigin: Boolean = false
    ) {
        val shouldCancelRouteCalculation =
            isRouteCalculationInProgress || isRouteRecalculationInProgress

        Log.d(
            ROUTE_LOG_TAG,
            "cancelCurrentRoute called. showMessage=$showMessage, resetCamera=$resetCamera, clearDestination=$clearDestination, clearOrigin=$clearOrigin, shouldCancelRouteCalculation=$shouldCancelRouteCalculation, isRouteCalculationInProgress=$isRouteCalculationInProgress, isRouteRecalculationInProgress=$isRouteRecalculationInProgress, routeActive=$routeActive"
        )

        val shouldClearManualOriginWaypointRoute = routeUsesManualOriginAsWaypoint
        val shouldClearDestination = clearDestination || shouldClearManualOriginWaypointRoute
        val shouldClearOrigin = clearOrigin || shouldClearManualOriginWaypointRoute

        routeCancelledByUser = true

        if (shouldCancelRouteCalculation) {
            viewModel.cancelRouteCalculation()
        }

        clearRouteRuntimeState()

        if (shouldClearDestination) {
            destination = null
            destinationTitle = ""
            pendingExternalDestination = null
            incomingDestinationHandled = true
            destinationMarker?.remove()
            destinationMarker = null
            temporarySavedPlaceMarker?.remove()
            temporarySavedPlaceMarker = null
        }

        if (shouldClearOrigin) {
            selectedOrigin = null
            selectedOriginTitle = ""
            selectedOriginMarkerVisible = false
            pendingExternalOrigin = null
            incomingOriginHandled = true
            selectedOriginMarker?.remove()
            selectedOriginMarker = null
        }

        finishRouteCalculationLoading()

        if (!isFragmentViewAlive()) {
            return
        }

        binding.cardRouteInfo.visibility = View.GONE
        binding.tvActiveRouteBottomSummary.text = getString(R.string.route_summary_placeholder)
        hideSearchSuggestions()

        if (shouldClearDestination) {
            suppressSearchTextWatcher = true
            binding.etSearchDestination.setText("")
            suppressSearchTextWatcher = false
            updateCompactSearchText()
        }

        if (shouldClearOrigin) {
            suppressSearchTextWatcher = true
            binding.etSearchOrigin.setText(getString(R.string.my_location_button))
            suppressSearchTextWatcher = false
            fillExpandedSearchFields()
        }

        setRouteDetailsExpanded(false)
        setRouteActiveUi(false)
        closeExpandedSearchPanel()
        updateRouteThroughOriginButtonVisibility()

        if (shouldClearDestination) {
            destination = null
            destinationTitle = ""
            destinationMarker?.remove()
            destinationMarker = null
            temporarySavedPlaceMarker?.remove()
            temporarySavedPlaceMarker = null
        }

        if (shouldClearOrigin) {
            selectedOrigin = null
            selectedOriginTitle = ""
            selectedOriginMarkerVisible = false
            selectedOriginMarker?.remove()
            selectedOriginMarker = null
        }

        redrawMap()

        if (resetCamera) {
            resetCameraToNormalView()
        }

        if (showMessage) {
            Toast.makeText(
                requireContext(),
                getString(R.string.route_cancelled_message),
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    /**
     * Cancela el cálculo de ruta solicitado por el usuario.
     */
    private fun cancelRouteCalculationByUser() {
        if (!isFragmentViewAlive()) {
            Log.w(
                ROUTE_LOG_TAG,
                "User route calculation cancellation ignored because fragment view is not alive."
            )
            return
        }

        Log.d(ROUTE_LOG_TAG, "User cancelled route calculation from calculate button.")
        cancelCurrentRoute(
            showMessage = false,
            resetCamera = false,
            clearDestination = true,
            clearOrigin = true
        )

        Toast.makeText(
            requireContext(),
            getString(R.string.route_calculation_cancelled_message),
            Toast.LENGTH_SHORT
        ).show()
    }

    /**
     * Expande o contrae el panel de detalles de la ruta.
     */
    private fun setRouteDetailsExpanded(expanded: Boolean) {
        routeDetailsExpanded = expanded

        if (!isFragmentViewAlive()) {
            return
        }

        binding.cardRouteInfo.visibility = if (expanded) {
            View.VISIBLE
        } else {
            View.GONE
        }
    }

    /**
     * Convierte minutos de ruta en texto de horas y minutos.
     */
    private fun formatDuration(minutes: Int): String {
        if (minutes < 60) {
            return getString(R.string.route_duration_minutes_short, minutes)
        }

        val hours = minutes / 60
        val remainingMinutes = minutes % 60

        return getString(
            R.string.route_duration_hours_minutes_short,
            hours,
            remainingMinutes
        )
    }

    /**
     * Calcula la hora estimada de llegada a partir de la duración.
     */
    private fun formatArrivalTime(durationMinutes: Int): String {
        val calendar = Calendar.getInstance()
        calendar.add(Calendar.MINUTE, durationMinutes)

        return SimpleDateFormat("HH:mm", Locale.getDefault()).format(calendar.time)
    }

    /**
     * Procesa un origen recibido desde favoritos u otro flujo.
     */
    private fun handleIncomingOrigin() {
        if (!isFragmentViewAlive()) {
            return
        }
        if (incomingOriginHandled) return
        incomingOriginHandled = true

        val externalOrigin = pendingExternalOrigin
        val lat = externalOrigin?.lat ?: arguments?.getDouble(ARG_ORIGIN_LAT)
        val lng = externalOrigin?.lng ?: arguments?.getDouble(ARG_ORIGIN_LNG)
        val name = externalOrigin?.name ?: arguments?.getString(ARG_ORIGIN_NAME)
        pendingExternalOrigin = null

        if (lat != null && lng != null) {
            if (blockRoutePointChangeIfRouteActive()) {
                return
            }

            val latLng = LatLng(lat, lng)
            val title = name ?: getString(R.string.map_selected_origin_name)

            selectedOrigin = latLng
            selectedOriginTitle = title
            selectedOriginMarkerVisible = true

            cancelCurrentRoute(showMessage = false, resetCamera = false)
            selectedOriginMarkerVisible = true
            redrawMap()

            googleMap?.animateCamera(
                CameraUpdateFactory.newLatLngZoom(latLng, 14f)
            )

            Toast.makeText(
                requireContext(),
                getString(R.string.origin_selected_format, title),
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    /**
     * Procesa un destino recibido desde favoritos o historial.
     */
    private fun handleIncomingDestination() {
        if (!isFragmentViewAlive()) {
            return
        }
        if (incomingDestinationHandled) return
        incomingDestinationHandled = true

        val externalDestination = pendingExternalDestination
        val lat = externalDestination?.lat ?: arguments?.getDouble(ARG_LAT)
        val lng = externalDestination?.lng ?: arguments?.getDouble(ARG_LNG)
        val name = externalDestination?.name ?: arguments?.getString(ARG_NAME)
        pendingExternalDestination = null

        if (lat != null && lng != null) {
            if (blockRoutePointChangeIfRouteActive()) {
                return
            }

            val latLng = LatLng(lat, lng)

            destination = latLng
            destinationTitle = name ?: getString(R.string.destination_default_name)

            cancelCurrentRoute(showMessage = false, resetCamera = false)
            redrawMap()

            googleMap?.animateCamera(
                CameraUpdateFactory.newLatLngZoom(latLng, 14f)
            )

            Toast.makeText(
                requireContext(),
                getString(R.string.destination_selected_format, destinationTitle),
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    /**
     * Muestra aviso cuando no hay vehículo activo para calcular rutas.
     */
    private fun showNoVehicleSelectedDialog() {
        if (!isFragmentViewAlive()) {
            return
        }

        val dialogView = layoutInflater.inflate(R.layout.dialog_no_vehicle_selected, null)

        val tvClose = dialogView.findViewById<TextView>(R.id.tvCloseNoVehicleDialog)
        val tvMessage = dialogView.findViewById<TextView>(R.id.tvNoVehicleMessage)
        val btnGoToVehicles =
            dialogView.findViewById<MaterialButton>(R.id.btnGoToVehiclesFromDialog)
        val btnCancel = dialogView.findViewById<MaterialButton>(R.id.btnCancelNoVehicleDialog)

        tvMessage.text = getString(R.string.vehicle_required_message)

        val dialog = AlertDialog.Builder(requireContext())
            .setView(dialogView)
            .create()

        tvClose.setOnClickListener {
            dialog.dismiss()
        }

        btnCancel.setOnClickListener {
            dialog.dismiss()
        }

        btnGoToVehicles.setOnClickListener {
            dialog.dismiss()
            (activity as? com.example.electroroutecyl.MainActivity)?.openVehiclesTab()
        }

        dialog.setOnShowListener {
            dialog.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        }

        dialog.show()
    }

    /**
     * Libera el binding para evitar referencias a vistas destruidas.
     */
    override fun onDestroyView() {
        if (isRouteCalculationInProgress || isRouteRecalculationInProgress) {
            Log.d(
                ROUTE_LOG_TAG,
                "onDestroyView cancelling active route calculation. isRouteCalculationInProgress=$isRouteCalculationInProgress, isRouteRecalculationInProgress=$isRouteRecalculationInProgress"
            )
            viewModel.cancelRouteCalculation()
            isRouteCalculationInProgress = false
            isRouteRecalculationInProgress = false
        }

        stopLocationUpdates()
        stopOrientationUpdates()
        navigationCameraHandler.removeCallbacks(resumeNavigationCameraRunnable)
        routeCalculationTimeoutHandler.removeCallbacks(routeCalculationTimeoutRunnable)

        googleMap?.setOnMarkerClickListener(null)
        googleMap?.setOnMapLongClickListener(null)
        googleMap?.setOnCameraMoveStartedListener(null)
        googleMap?.setOnCameraIdleListener(null)

        temporarySavedPlaceMarker?.remove()
        temporarySavedPlaceMarker = null

        destinationMarker?.remove()
        destinationMarker = null

        selectedOriginMarker?.remove()
        selectedOriginMarker = null

        userLocationMarker?.remove()
        userLocationMarker = null
        stationMapMarkers.clear()
        stationIconCache.clear()
        lastStationMarkerSize = null

        currentRouteLoadingDialog?.dismiss()
        currentRouteLoadingDialog = null

        currentStationBottomSheet?.dismiss()
        currentStationBottomSheet = null

        googleMap?.clear()
        googleMap = null


        searchSuggestionsRunnable?.let {
            searchSuggestionsHandler.removeCallbacks(it)
        }
        searchSuggestionsRunnable = null
        originAutocompleteSessionToken = null
        destinationAutocompleteSessionToken = null

        _binding = null

        super.onDestroyView()
    }

    /**
     * Agrupa claves de argumentos y métodos de creación del fragmento.
     */
    companion object {
        private const val ARG_LAT = "arg_lat"
        private const val ARG_LNG = "arg_lng"
        private const val ARG_NAME = "arg_name"
        private const val ARG_ORIGIN_LAT = "arg_origin_lat"
        private const val ARG_ORIGIN_LNG = "arg_origin_lng"
        private const val ARG_ORIGIN_NAME = "arg_origin_name"
        private const val STATE_HAS_DESTINATION = "state_has_destination"
        private const val STATE_DESTINATION_LAT = "state_destination_lat"
        private const val STATE_DESTINATION_LNG = "state_destination_lng"
        private const val STATE_DESTINATION_TITLE = "state_destination_title"
        private const val STATE_HAS_SELECTED_ORIGIN = "state_has_selected_origin"
        private const val STATE_SELECTED_ORIGIN_LAT = "state_selected_origin_lat"
        private const val STATE_SELECTED_ORIGIN_LNG = "state_selected_origin_lng"
        private const val STATE_SELECTED_ORIGIN_TITLE = "state_selected_origin_title"
        private const val STATE_SELECTED_ORIGIN_MARKER_VISIBLE = "state_selected_origin_marker_visible"
        private const val STATE_ROUTE_POLYLINE = "state_route_polyline"
        private const val STATE_ROUTE_CALCULATION = "state_route_calculation"
        private const val STATE_ROUTE_ACTIVE = "state_route_active"
        private const val STATE_ROUTE_DETAILS_EXPANDED = "state_route_details_expanded"
        private const val STATE_ROUTE_USES_MANUAL_ORIGIN = "state_route_uses_manual_origin"
        private const val STATE_LAST_ROUTE_DATA = "state_last_route_data"
        private const val STATE_LAST_ROUTE_BATTERY = "state_last_route_battery"
        private const val STATE_LAST_ROUTE_TYPE = "state_last_route_type"
        private const val STATE_INCOMING_ORIGIN_HANDLED = "state_incoming_origin_handled"
        private const val STATE_INCOMING_DESTINATION_HANDLED = "state_incoming_destination_handled"

        private const val LOCATION_UPDATE_INTERVAL_MS = 5000L
        private const val LOCATION_FASTEST_INTERVAL_MS = 2500L
        private const val LOCATION_MIN_DISTANCE_METERS = 5f

        private const val NORMAL_MAP_ZOOM = 12f
        private const val NORTH_BEARING = 0f
        private const val TOP_DOWN_TILT = 0f

        private const val NAVIGATION_ZOOM = 17f
        private const val NAVIGATION_TILT = 45f
        private const val NAVIGATION_CAMERA_AUTO_RESUME_MS = 10000L
        private const val CAMERA_BEARING_UPDATE_INTERVAL_MS = 1200L
        private const val MIN_BEARING_CHANGE_DEGREES = 2.5f
        private const val CAMERA_MIN_BEARING_CHANGE_DEGREES = 8f
        private const val BEARING_SMOOTHING_FACTOR = 0.12f
        private const val CAMERA_ANIMATION_DURATION_MS = 700

        private const val OFF_ROUTE_TOLERANCE_METERS = 80.0
        private const val DESTINATION_ARRIVAL_DISTANCE_METERS = 40f
        private const val ROUTE_RECALCULATION_COOLDOWN_MS = 20000L
        private const val CALCULATE_ROUTE_CLICK_DEBOUNCE_MS = 800L
        private const val ROUTE_CALCULATION_TIMEOUT_MS = 45000L
        private const val ROUTE_LOG_TAG = "RouteDebug"
        private const val TEMPERATURE_UPDATE_INTERVAL_MS = 5 * 60 * 1000L
        private const val MIN_SEARCH_QUERY_LENGTH = 3
        private const val SEARCH_SUGGESTIONS_DEBOUNCE_MS = 500L
        private const val MAX_SEARCH_SUGGESTIONS = 5

        /**
         * Crea el fragmento con los argumentos necesarios para abrirlo.
         */
        fun newInstance(lat: Double, lng: Double, name: String): MapFragment {
            return MapFragment().apply {
                arguments = Bundle().apply {
                    putDouble(ARG_LAT, lat)
                    putDouble(ARG_LNG, lng)
                    putString(ARG_NAME, name)
                }
            }
        }

        /**
         * Crea el mapa con un origen manual precargado desde otro flujo.
         */
        fun newInstanceWithOrigin(lat: Double, lng: Double, name: String): MapFragment {
            return MapFragment().apply {
                arguments = Bundle().apply {
                    putDouble(ARG_ORIGIN_LAT, lat)
                    putDouble(ARG_ORIGIN_LNG, lng)
                    putString(ARG_ORIGIN_NAME, name)
                }
            }
        }
    }
}
