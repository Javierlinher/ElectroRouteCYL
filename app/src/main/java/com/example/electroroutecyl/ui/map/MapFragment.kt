package com.example.electroroutecyl.ui.map

import android.Manifest
import android.app.AlertDialog
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.os.Bundle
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
import androidx.core.content.ContextCompat
import androidx.core.graphics.createBitmap
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import com.example.electroroutecyl.BuildConfig
import com.example.electroroutecyl.R
import com.example.electroroutecyl.data.model.ChargingStation
import com.example.electroroutecyl.data.model.InsufficientBatteryInfo
import com.example.electroroutecyl.data.model.RouteCalculation
import com.example.electroroutecyl.data.model.RouteResultMode
import com.example.electroroutecyl.data.model.RouteType
import com.example.electroroutecyl.databinding.FragmentMapBinding
import com.example.electroroutecyl.databinding.StationBottomSheetBinding
import com.example.electroroutecyl.viewmodel.MapViewModel
import com.google.android.gms.location.LocationServices
import com.google.android.gms.maps.CameraUpdateFactory
import com.google.android.gms.maps.GoogleMap
import com.google.android.gms.maps.GoogleMap.OnMarkerClickListener
import com.google.android.gms.maps.OnMapReadyCallback
import com.google.android.gms.maps.SupportMapFragment
import com.google.android.gms.maps.model.BitmapDescriptor
import com.google.android.gms.maps.model.BitmapDescriptorFactory
import com.google.android.gms.maps.model.LatLng
import com.google.android.gms.maps.model.Marker
import com.google.android.gms.maps.model.MarkerOptions
import com.google.android.gms.maps.model.PolylineOptions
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

class MapFragment : Fragment(), OnMapReadyCallback {

    private var _binding: FragmentMapBinding? = null
    private val binding get() = _binding!!

    private val viewModel: MapViewModel by viewModels()

    private var googleMap: GoogleMap? = null
    private lateinit var placesClient: PlacesClient

    private var currentLocation: LatLng? = null
    private var destination: LatLng? = null
    private var destinationTitle: String = ""

    private var temporarySavedPlaceMarker: Marker? = null
    private var routeDetailsExpanded = false

    private val stationMarkers = mutableMapOf<String, ChargingStation>()

    private val fusedLocationClient by lazy {
        LocationServices.getFusedLocationProviderClient(requireActivity())
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentMapBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        placesClient = Places.createClient(requireContext())

        val mapFragment =
            childFragmentManager.findFragmentById(R.id.mapContainer) as SupportMapFragment
        mapFragment.getMapAsync(this)

        setupSearch()
        setupButtons()
        observeViewModel()

        viewModel.loadInitialData(requireContext())
        handleIncomingDestination()
    }

    private fun setupButtons() {
        binding.btnMyLocation.setOnClickListener {
            moveToUserLocation()
        }

        binding.btnSearchPlace.setOnClickListener {
            performSearch()
        }

        binding.btnCalculateRoute.setOnClickListener {
            showRouteDialog()
        }

        binding.btnSaveRoute.setOnClickListener {
            viewModel.saveCurrentRoute()
        }

        binding.btnToggleRouteDetails.setOnClickListener {
            setRouteDetailsExpanded(!routeDetailsExpanded)
        }
    }

    private fun setupSearch() {
        binding.etSearch.setOnEditorActionListener { _, actionId, event ->
            val isSearchAction = actionId == EditorInfo.IME_ACTION_SEARCH
            val isEnterAction = event?.keyCode == KeyEvent.KEYCODE_ENTER &&
                    event.action == KeyEvent.ACTION_DOWN

            if (isSearchAction || isEnterAction) {
                performSearch()
                true
            } else {
                false
            }
        }
    }

    private fun performSearch() {
        val query = binding.etSearch.text.toString().trim()

        if (query.isEmpty()) {
            Toast.makeText(
                requireContext(),
                getString(R.string.search_place_hint),
                Toast.LENGTH_SHORT
            ).show()
            return
        }

        searchPlace(query)
    }

    private fun searchPlace(query: String) {
        val request = FindAutocompletePredictionsRequest.builder()
            .setQuery(query)
            .build()

        placesClient.findAutocompletePredictions(request)
            .addOnSuccessListener { predictionsResponse ->
                if (predictionsResponse.autocompletePredictions.isEmpty()) {
                    Toast.makeText(
                        requireContext(),
                        getString(R.string.no_search_results),
                        Toast.LENGTH_SHORT
                    ).show()
                    return@addOnSuccessListener
                }

                val placeId = predictionsResponse.autocompletePredictions.first().placeId

                val fetchRequest = FetchPlaceRequest.newInstance(
                    placeId,
                    listOf(Place.Field.LOCATION, Place.Field.DISPLAY_NAME)
                )

                placesClient.fetchPlace(fetchRequest)
                    .addOnSuccessListener { placeResponse ->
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

                        destination = location
                        destinationTitle =
                            place.displayName ?: getString(R.string.destination_default_name)

                        redrawMap()

                        googleMap?.animateCamera(
                            CameraUpdateFactory.newLatLngZoom(location, 14f)
                        )

                        Toast.makeText(
                            requireContext(),
                            getString(R.string.destination_selected_format, destinationTitle),
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                    .addOnFailureListener {
                        Toast.makeText(
                            requireContext(),
                            it.message ?: getString(R.string.place_search_error),
                            Toast.LENGTH_SHORT
                        ).show()
                    }
            }
            .addOnFailureListener {
                Toast.makeText(
                    requireContext(),
                    it.message ?: getString(R.string.place_search_error),
                    Toast.LENGTH_SHORT
                ).show()
            }
    }

    private fun showRouteDialog() {
        val origin = currentLocation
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
                }
            )

            dialog.dismiss()
        }

        dialog.setOnShowListener {
            dialog.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        }

        dialog.show()
    }

    override fun onMapReady(map: GoogleMap) {
        googleMap = map

        map.uiSettings.isZoomControlsEnabled = true
        map.uiSettings.isCompassEnabled = true
        map.uiSettings.isMapToolbarEnabled = true
        map.uiSettings.isMyLocationButtonEnabled = false

        enableMyLocationLayer()

        map.setOnMarkerClickListener(OnMarkerClickListener { marker ->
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
            showSavePlaceDialog(latLng)
        }

        moveToUserLocation()
        redrawMap()
        handleIncomingDestination()
    }

    private fun enableMyLocationLayer() {
        val map = googleMap ?: return

        if (ContextCompat.checkSelfPermission(
                requireContext(),
                Manifest.permission.ACCESS_FINE_LOCATION
            ) == PackageManager.PERMISSION_GRANTED
        ) {
            map.isMyLocationEnabled = true
        } else {
            requestPermissions(
                arrayOf(Manifest.permission.ACCESS_FINE_LOCATION),
                REQUEST_LOCATION_PERMISSION
            )
        }
    }

    private fun moveToUserLocation() {
        if (ContextCompat.checkSelfPermission(
                requireContext(),
                Manifest.permission.ACCESS_FINE_LOCATION
            ) == PackageManager.PERMISSION_GRANTED
        ) {
            googleMap?.isMyLocationEnabled = true

            fusedLocationClient.lastLocation.addOnSuccessListener { location ->
                if (location != null) {
                    val latLng = LatLng(location.latitude, location.longitude)
                    currentLocation = latLng

                    viewModel.loadCurrentLocationTemperature(
                        lat = latLng.latitude,
                        lng = latLng.longitude
                    )

                    googleMap?.animateCamera(CameraUpdateFactory.newLatLngZoom(latLng, 12f))
                } else {
                    Toast.makeText(
                        requireContext(),
                        getString(R.string.location_error),
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }
        } else {
            requestPermissions(
                arrayOf(Manifest.permission.ACCESS_FINE_LOCATION),
                REQUEST_LOCATION_PERMISSION
            )
        }
    }

    private fun redrawMap() {
        val map = googleMap ?: return

        map.clear()
        temporarySavedPlaceMarker = null
        stationMarkers.clear()

        val stationIcon = bitmapDescriptorFromVector(R.drawable.iconoestacioncarga)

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
            }
        }

        destination?.let { dest ->
            map.addMarker(
                MarkerOptions()
                    .position(dest)
                    .title(destinationTitle.ifBlank { getString(R.string.destination_default_name) })
            )
        }
    }

    private fun bitmapDescriptorFromVector(vectorResId: Int): BitmapDescriptor? {
        val drawable = ContextCompat.getDrawable(requireContext(), vectorResId) ?: return null

        val targetWidth = 72
        val targetHeight = 72

        drawable.setBounds(0, 0, targetWidth, targetHeight)

        val bitmap: Bitmap = createBitmap(targetWidth, targetHeight)
        val canvas = Canvas(bitmap)
        drawable.draw(canvas)

        return BitmapDescriptorFactory.fromBitmap(bitmap)
    }

    private fun showSavePlaceDialog(latLng: LatLng) {
        temporarySavedPlaceMarker?.remove()

        temporarySavedPlaceMarker = googleMap?.addMarker(
            MarkerOptions()
                .position(latLng)
                .title(getString(R.string.save_place_title))
        )

        val dialogView = layoutInflater.inflate(R.layout.dialog_save_place, null)

        val etName = dialogView.findViewById<EditText>(R.id.etSavedPlaceName)
        val spinnerType = dialogView.findViewById<Spinner>(R.id.spinnerSavedPlaceType)
        val tvClose = dialogView.findViewById<TextView>(R.id.tvCloseSavePlaceDialog)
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

        fun cancelSavePlace() {
            temporarySavedPlaceMarker?.remove()
            temporarySavedPlaceMarker = null
            dialog.dismiss()
        }

        tvClose.setOnClickListener {
            cancelSavePlace()
        }

        btnCancel.setOnClickListener {
            cancelSavePlace()
        }

        btnConfirm.setOnClickListener {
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

    private fun showStationBottomSheet(station: ChargingStation) {
        val dialog = BottomSheetDialog(requireContext())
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
            destination = LatLng(station.latitud, station.longitud)
            destinationTitle = station.nombre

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

        dialog.setContentView(sheetBinding.root)
        dialog.show()
    }

    private fun observeViewModel() {
        viewModel.currentVehicle.observe(viewLifecycleOwner) { vehicle ->
            if (vehicle == null) {
                binding.tvVehicleSummary.text = getString(R.string.no_vehicle_selected)
            } else {
                binding.tvVehicleSummary.text = getString(
                    R.string.map_vehicle_summary_format,
                    vehicle.nombreVisible,
                    vehicle.bateriaMaximaKwh,
                    vehicle.consumoMedioKwh100km
                )
            }
        }

        viewModel.currentLocationTemperature.observe(viewLifecycleOwner) { temperature ->
            binding.tvCurrentTemperature.text =
                if (temperature == null) {
                    getString(R.string.temperature_loading)
                } else {
                    getString(R.string.temperature_short_format, temperature)
                }
        }

        viewModel.chargingStations.observe(viewLifecycleOwner) {
            redrawMap()
        }

        viewModel.routePolyline.observe(viewLifecycleOwner) { encoded ->
            redrawMap()

            val points = PolyUtil.decode(encoded)
            googleMap?.addPolyline(
                PolylineOptions()
                    .addAll(points)
                    .width(10f)
            )
        }

        viewModel.routeCalculation.observe(viewLifecycleOwner) { calculation ->
            showRouteCalculation(calculation)
        }

        viewModel.insufficientBatteryInfo.observe(viewLifecycleOwner) { info ->
            showInsufficientBatteryDialog(info)
        }

        viewModel.message.observe(viewLifecycleOwner) { message ->
            Toast.makeText(requireContext(), message, Toast.LENGTH_SHORT).show()
        }
    }

    private fun showInsufficientBatteryDialog(info: InsufficientBatteryInfo) {
        AlertDialog.Builder(requireContext())
            .setTitle(R.string.insufficient_battery_title)
            .setMessage(
                getString(
                    R.string.insufficient_battery_message,
                    info.estimatedArrivalBatteryPercent,
                    info.reserveBatteryPercent,
                    info.distanceKm,
                    info.estimatedRangeKm
                )
            )
            .setPositiveButton(R.string.route_option_find_charging_station) { _, _ ->
                viewModel.calculateRouteViaBestChargingStation()
            }
            .setNegativeButton(R.string.route_option_continue_anyway) { _, _ ->
                viewModel.keepDirectRouteDespiteLowBattery()
            }
            .setNeutralButton(R.string.route_option_nearest_station) { _, _ ->
                viewModel.calculateRouteToNearestReachableStation()
            }
            .show()
    }

    private fun showRouteCalculation(calculation: RouteCalculation) {
        binding.cardRouteInfo.visibility = View.VISIBLE
        setRouteDetailsExpanded(false)

        val effectiveDuration = calculation.totalDurationWithChargingMin ?: calculation.durationMin
        val arrivalTime = formatArrivalTime(effectiveDuration)

        binding.tvRouteSummaryShort.text = getString(
            R.string.route_summary_collapsed,
            calculation.distanceKm,
            formatDuration(effectiveDuration),
            calculation.estimatedArrivalBatteryPercent,
            arrivalTime
        )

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
    }

    private fun setRouteDetailsExpanded(expanded: Boolean) {
        routeDetailsExpanded = expanded

        binding.layoutRouteDetails.visibility = if (expanded) {
            View.VISIBLE
        } else {
            View.GONE
        }

        binding.btnToggleRouteDetails.text = if (expanded) {
            getString(R.string.hide_details_action)
        } else {
            getString(R.string.show_details_action)
        }
    }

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

    private fun formatArrivalTime(durationMinutes: Int): String {
        val calendar = Calendar.getInstance()
        calendar.add(Calendar.MINUTE, durationMinutes)

        return SimpleDateFormat("HH:mm", Locale.getDefault()).format(calendar.time)
    }

    private fun handleIncomingDestination() {
        val lat = arguments?.getDouble(ARG_LAT)
        val lng = arguments?.getDouble(ARG_LNG)
        val name = arguments?.getString(ARG_NAME)

        if (lat != null && lng != null) {
            val latLng = LatLng(lat, lng)

            destination = latLng
            destinationTitle = name ?: getString(R.string.destination_default_name)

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

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)

        if (requestCode == REQUEST_LOCATION_PERMISSION) {
            if (grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                enableMyLocationLayer()
                moveToUserLocation()
            } else {
                Toast.makeText(
                    requireContext(),
                    getString(R.string.location_permission_denied),
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    companion object {
        private const val ARG_LAT = "arg_lat"
        private const val ARG_LNG = "arg_lng"
        private const val ARG_NAME = "arg_name"
        private const val REQUEST_LOCATION_PERMISSION = 1001

        fun newInstance(lat: Double, lng: Double, name: String): MapFragment {
            return MapFragment().apply {
                arguments = Bundle().apply {
                    putDouble(ARG_LAT, lat)
                    putDouble(ARG_LNG, lng)
                    putString(ARG_NAME, name)
                }
            }
        }
    }
}