package com.example.electroroutecyl.ui.map

import android.Manifest
import android.app.AlertDialog
import android.content.pm.PackageManager
import android.os.Bundle
import android.view.KeyEvent
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.widget.ArrayAdapter
import android.widget.EditText
import android.widget.Spinner
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import com.example.electroroutecyl.BuildConfig
import com.example.electroroutecyl.R
import com.example.electroroutecyl.data.model.RouteCalculation
import com.example.electroroutecyl.data.model.RouteType
import com.example.electroroutecyl.databinding.FragmentMapBinding
import com.example.electroroutecyl.viewmodel.MapViewModel
import com.google.android.gms.location.LocationServices
import com.google.android.gms.maps.CameraUpdateFactory
import com.google.android.gms.maps.GoogleMap
import com.google.android.gms.maps.GoogleMap.OnMarkerClickListener
import com.google.android.gms.maps.OnMapReadyCallback
import com.google.android.gms.maps.SupportMapFragment
import com.google.android.gms.maps.model.LatLng
import com.google.android.gms.maps.model.MarkerOptions
import com.google.android.gms.maps.model.PolylineOptions
import com.google.android.libraries.places.api.Places
import com.google.android.libraries.places.api.model.Place
import com.google.android.libraries.places.api.net.FetchPlaceRequest
import com.google.android.libraries.places.api.net.FindAutocompletePredictionsRequest
import com.google.android.libraries.places.api.net.PlacesClient
import com.google.maps.android.PolyUtil

class MapFragment : Fragment(), OnMapReadyCallback {

    private var _binding: FragmentMapBinding? = null
    private val binding get() = _binding!!

    private val viewModel: MapViewModel by viewModels()

    private var googleMap: GoogleMap? = null
    private lateinit var placesClient: PlacesClient

    private var currentLocation: LatLng? = null
    private var destination: LatLng? = null
    private var destinationTitle: String = ""

    private val fusedLocationClient by lazy {
        LocationServices.getFusedLocationProviderClient(requireActivity())
    }

    private val locationPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (granted) {
                moveToUserLocation()
            } else {
                Toast.makeText(
                    requireContext(),
                    getString(R.string.location_permission_denied),
                    Toast.LENGTH_SHORT
                ).show()
            }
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

        viewModel.loadInitialData()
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

                        googleMap?.clear()

                        googleMap?.addMarker(
                            MarkerOptions()
                                .position(location)
                                .title(destinationTitle)
                        )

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

        spinner.adapter = ArrayAdapter(
            requireContext(),
            android.R.layout.simple_spinner_dropdown_item,
            listOf(
                getString(R.string.route_type_city),
                getString(R.string.route_type_mixed),
                getString(R.string.route_type_highway)
            )
        )

        etBattery.setText("100")

        AlertDialog.Builder(requireContext())
            .setTitle(getString(R.string.route_options_title))
            .setView(dialogView)
            .setPositiveButton(getString(R.string.calculate_route_action)) { _, _ ->
                val battery = etBattery.text.toString().toIntOrNull()

                if (battery == null || battery !in 1..100) {
                    Toast.makeText(
                        requireContext(),
                        getString(R.string.invalid_battery_percent),
                        Toast.LENGTH_SHORT
                    ).show()
                    return@setPositiveButton
                }

                val type = when (spinner.selectedItemPosition) {
                    0 -> RouteType.CITY
                    1 -> RouteType.MIXED
                    else -> RouteType.HIGHWAY
                }

                viewModel.calculateRouteWithConditions(
                    origin.latitude,
                    origin.longitude,
                    dest.latitude,
                    dest.longitude,
                    BuildConfig.ROUTES_API_KEY,
                    battery,
                    type
                )
            }
            .setNegativeButton(R.string.cancel_action, null)
            .show()
    }

    override fun onMapReady(map: GoogleMap) {
        googleMap = map

        map.uiSettings.isZoomControlsEnabled = true
        map.uiSettings.isCompassEnabled = true
        map.uiSettings.isMapToolbarEnabled = true

        map.setOnMarkerClickListener(OnMarkerClickListener {
            it.showInfoWindow()
            false
        })

        moveToUserLocation()
    }

    private fun moveToUserLocation() {
        if (ContextCompat.checkSelfPermission(
                requireContext(),
                Manifest.permission.ACCESS_FINE_LOCATION
            ) == PackageManager.PERMISSION_GRANTED
        ) {
            fusedLocationClient.lastLocation.addOnSuccessListener { location ->
                if (location != null) {
                    val latLng = LatLng(location.latitude, location.longitude)
                    currentLocation = latLng
                    googleMap?.moveCamera(CameraUpdateFactory.newLatLngZoom(latLng, 12f))
                } else {
                    Toast.makeText(
                        requireContext(),
                        getString(R.string.location_error),
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }
        } else {
            locationPermissionLauncher.launch(Manifest.permission.ACCESS_FINE_LOCATION)
        }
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

        viewModel.routePolyline.observe(viewLifecycleOwner) { encoded ->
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

        viewModel.message.observe(viewLifecycleOwner) { message ->
            Toast.makeText(requireContext(), message, Toast.LENGTH_SHORT).show()
        }
    }

    private fun showRouteCalculation(calculation: RouteCalculation) {
        binding.cardRouteInfo.visibility = View.VISIBLE

        binding.tvDistanceDuration.text = getString(
            R.string.route_info_format,
            calculation.distanceKm,
            calculation.durationMin
        )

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

        binding.tvEstimatedRangeValue.text = getString(
            R.string.estimated_range_format,
            calculation.estimatedRangeKm
        )

        binding.tvArrivalBatteryValue.text = getString(
            R.string.arrival_battery_format,
            calculation.estimatedArrivalBatteryPercent
        )
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}