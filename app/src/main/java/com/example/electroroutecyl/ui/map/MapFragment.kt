package com.example.electroroutecyl.ui.map

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import android.view.KeyEvent
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import com.example.electroroutecyl.R
import com.example.electroroutecyl.data.model.ChargingStation
import com.example.electroroutecyl.databinding.FragmentMapBinding
import com.example.electroroutecyl.viewmodel.MapViewModel
import com.google.android.gms.location.LocationServices
import com.google.android.gms.maps.CameraUpdateFactory
import com.google.android.gms.maps.GoogleMap
import com.google.android.gms.maps.OnMapReadyCallback
import com.google.android.gms.maps.SupportMapFragment
import com.google.android.gms.maps.model.LatLng
import com.google.android.gms.maps.model.MarkerOptions
import com.google.android.libraries.places.api.Places
import com.google.android.libraries.places.api.model.Place
import com.google.android.libraries.places.api.net.FetchPlaceRequest
import com.google.android.libraries.places.api.net.FindAutocompletePredictionsRequest
import com.google.android.libraries.places.api.net.PlacesClient

class MapFragment : Fragment(), OnMapReadyCallback {

    private var _binding: FragmentMapBinding? = null
    private val binding get() = _binding!!

    private val viewModel: MapViewModel by viewModels()

    private var googleMap: GoogleMap? = null
    private var chargingStations: List<ChargingStation> = emptyList()
    private lateinit var placesClient: PlacesClient

    private val fusedLocationClient by lazy {
        LocationServices.getFusedLocationProviderClient(requireActivity())
    }

    private val requestLocationPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (granted) {
                enableMyLocation()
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

        setupMap()
        setupListeners()
        setupSearch()
        observeViewModel()

        viewModel.loadChargingStations()
    }

    private fun setupMap() {
        val mapFragment =
            childFragmentManager.findFragmentById(R.id.mapContainer) as SupportMapFragment
        mapFragment.getMapAsync(this)
    }

    private fun setupListeners() {
        binding.btnMyLocation.setOnClickListener {
            checkLocationPermissionAndMove()
        }
    }

    private fun setupSearch() {
        binding.etSearch.setOnEditorActionListener { _, actionId, event ->
            val isSearchAction = actionId == EditorInfo.IME_ACTION_SEARCH
            val isEnterKey = event?.keyCode == KeyEvent.KEYCODE_ENTER && event.action == KeyEvent.ACTION_DOWN

            if (isSearchAction || isEnterKey) {
                val query = binding.etSearch.text.toString().trim()
                if (query.isNotBlank()) {
                    searchPlace(query)
                }
                true
            } else {
                false
            }
        }
    }

    private fun observeViewModel() {
        viewModel.chargingStations.observe(viewLifecycleOwner) { stations ->
            chargingStations = stations
            drawChargingStations()
        }

        viewModel.message.observe(viewLifecycleOwner) { message ->
            Toast.makeText(requireContext(), message, Toast.LENGTH_SHORT).show()
        }
    }

    override fun onMapReady(map: GoogleMap) {
        googleMap = map
        configureMapUi()
        enableMyLocation()
        drawChargingStations()
        checkLocationPermissionAndMove()
    }

    private fun configureMapUi() {
        googleMap?.uiSettings?.apply {
            isZoomControlsEnabled = true
            isMapToolbarEnabled = true
            isCompassEnabled = true
        }

        googleMap?.setOnMarkerClickListener { marker ->
            marker.showInfoWindow()
            false
        }
    }

    private fun drawChargingStations() {
        val map = googleMap ?: return

        map.clear()

        chargingStations.forEach { station ->
            if (station.latitud != 0.0 || station.longitud != 0.0) {
                val position = LatLng(station.latitud, station.longitud)
                val connectorText = station.tipoConector.joinToString(", ")

                val snippet = buildString {
                    append(station.direccion)

                    if (station.operador.isNotBlank()) {
                        append("\n")
                        append(getString(R.string.station_operator_format, station.operador))
                    }

                    if (connectorText.isNotBlank()) {
                        append("\n")
                        append(getString(R.string.station_connector_format, connectorText))
                    }
                }

                map.addMarker(
                    MarkerOptions()
                        .position(position)
                        .title(station.nombre)
                        .snippet(snippet)
                )
            }
        }
    }

    private fun searchPlace(query: String) {
        val request = FindAutocompletePredictionsRequest.builder()
            .setQuery(query)
            .build()

        placesClient.findAutocompletePredictions(request)
            .addOnSuccessListener { response ->
                if (response.autocompletePredictions.isEmpty()) {
                    Toast.makeText(
                        requireContext(),
                        getString(R.string.no_search_results),
                        Toast.LENGTH_SHORT
                    ).show()
                    return@addOnSuccessListener
                }

                val prediction = response.autocompletePredictions.first()
                val placeId = prediction.placeId

                val placeFields = listOf(
                    Place.Field.ID,
                    Place.Field.DISPLAY_NAME,
                    Place.Field.LOCATION
                )

                val fetchRequest = FetchPlaceRequest.newInstance(placeId, placeFields)

                placesClient.fetchPlace(fetchRequest)
                    .addOnSuccessListener { placeResponse ->
                        val place = placeResponse.place
                        val location = place.location
                        val displayName = place.displayName ?: getString(R.string.destination_default_name)

                        if (location != null) {
                            moveToLocation(location, displayName)
                        } else {
                            Toast.makeText(
                                requireContext(),
                                getString(R.string.place_without_location),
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
            .addOnFailureListener {
                Toast.makeText(
                    requireContext(),
                    it.message ?: getString(R.string.place_search_error),
                    Toast.LENGTH_SHORT
                ).show()
            }
    }

    private fun moveToLocation(latLng: LatLng, title: String) {
        googleMap?.apply {
            drawChargingStations()

            addMarker(
                MarkerOptions()
                    .position(latLng)
                    .title(title)
            )

            animateCamera(CameraUpdateFactory.newLatLngZoom(latLng, 14f))
        }
    }

    private fun checkLocationPermissionAndMove() {
        if (hasFineLocationPermission()) {
            enableMyLocation()
            moveToUserLocation()
        } else {
            requestLocationPermissionLauncher.launch(Manifest.permission.ACCESS_FINE_LOCATION)
        }
    }

    private fun hasFineLocationPermission(): Boolean {
        return ContextCompat.checkSelfPermission(
            requireContext(),
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
    }

    private fun enableMyLocation() {
        if (!hasFineLocationPermission()) return
        googleMap?.isMyLocationEnabled = true
    }

    private fun moveToUserLocation() {
        if (!hasFineLocationPermission()) return

        fusedLocationClient.lastLocation
            .addOnSuccessListener { location ->
                if (location != null) {
                    val userLatLng = LatLng(location.latitude, location.longitude)
                    googleMap?.animateCamera(
                        CameraUpdateFactory.newLatLngZoom(userLatLng, 12f)
                    )
                } else if (chargingStations.isNotEmpty()) {
                    val firstStation = chargingStations.first()
                    val fallback = LatLng(firstStation.latitud, firstStation.longitud)
                    googleMap?.moveCamera(CameraUpdateFactory.newLatLngZoom(fallback, 8f))
                }
            }
            .addOnFailureListener {
                Toast.makeText(
                    requireContext(),
                    getString(R.string.location_error),
                    Toast.LENGTH_SHORT
                ).show()
            }
    }

    override fun onResume() {
        super.onResume()
        drawChargingStations()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        googleMap = null
        _binding = null
    }
}