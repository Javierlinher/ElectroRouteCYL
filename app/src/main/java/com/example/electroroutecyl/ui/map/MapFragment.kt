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
import com.example.electroroutecyl.BuildConfig
import com.example.electroroutecyl.R
import com.example.electroroutecyl.data.model.ChargingStation
import com.example.electroroutecyl.databinding.FragmentMapBinding
import com.example.electroroutecyl.viewmodel.MapViewModel
import com.google.android.gms.location.LocationServices
import com.google.android.gms.maps.CameraUpdateFactory
import com.google.android.gms.maps.GoogleMap
import com.google.android.gms.maps.GoogleMap.OnMarkerClickListener
import com.google.android.gms.maps.OnMapReadyCallback
import com.google.android.gms.maps.SupportMapFragment
import com.google.android.gms.maps.model.*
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
    private var chargingStations: List<ChargingStation> = emptyList()
    private lateinit var placesClient: PlacesClient

    private var currentLocation: LatLng? = null
    private var destination: LatLng? = null
    private var routePolyline: Polyline? = null

    private val fusedLocationClient by lazy {
        LocationServices.getFusedLocationProviderClient(requireActivity())
    }

    private val locationPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (granted) {
                enableLocation()
                moveToUserLocation()
            } else {
                Toast.makeText(requireContext(), getString(R.string.location_permission_denied), Toast.LENGTH_SHORT).show()
            }
        }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = FragmentMapBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        placesClient = Places.createClient(requireContext())

        setupMap()
        setupSearch()
        setupListeners()
        observeViewModel()

        viewModel.loadChargingStations()
    }

    private fun setupMap() {
        val mapFragment = childFragmentManager.findFragmentById(R.id.mapContainer) as SupportMapFragment
        mapFragment.getMapAsync(this)
    }

    private fun setupListeners() {
        binding.btnMyLocation.setOnClickListener {
            checkLocationPermission()
        }
    }

    private fun setupSearch() {
        binding.etSearch.setOnEditorActionListener { _, actionId, event ->
            val search = actionId == EditorInfo.IME_ACTION_SEARCH ||
                    (event?.keyCode == KeyEvent.KEYCODE_ENTER && event.action == KeyEvent.ACTION_DOWN)

            if (search) {
                val query = binding.etSearch.text.toString().trim()
                if (query.isNotEmpty()) searchPlace(query)
                true
            } else false
        }
    }

    private fun observeViewModel() {

        viewModel.chargingStations.observe(viewLifecycleOwner) {
            chargingStations = it
            redrawMap()
        }

        viewModel.routePolyline.observe(viewLifecycleOwner) {
            drawRoute(it)
        }

        viewModel.routeInfo.observe(viewLifecycleOwner) { (distance, duration) ->
            val text = getString(R.string.route_info_format, distance, duration)
            Toast.makeText(requireContext(), text, Toast.LENGTH_LONG).show()
        }

        viewModel.message.observe(viewLifecycleOwner) {
            Toast.makeText(requireContext(), it, Toast.LENGTH_SHORT).show()
        }
    }

    override fun onMapReady(map: GoogleMap) {
        googleMap = map

        map.uiSettings.apply {
            isZoomControlsEnabled = true
            isCompassEnabled = true
        }

        map.setOnMarkerClickListener(OnMarkerClickListener {
            it.showInfoWindow()
            false
        })

        enableLocation()
        redrawMap()
        checkLocationPermission()
    }

    private fun redrawMap() {
        val map = googleMap ?: return

        map.clear()

        chargingStations.forEach {
            val pos = LatLng(it.latitud, it.longitud)
            map.addMarker(
                MarkerOptions()
                    .position(pos)
                    .title(it.nombre)
                    .snippet(it.direccion)
            )
        }

        destination?.let {
            map.addMarker(MarkerOptions().position(it).title("Destino"))
        }
    }

    private fun searchPlace(query: String) {

        val request = FindAutocompletePredictionsRequest.builder()
            .setQuery(query)
            .build()

        placesClient.findAutocompletePredictions(request)
            .addOnSuccessListener { response ->

                if (response.autocompletePredictions.isEmpty()) {
                    Toast.makeText(requireContext(), getString(R.string.no_search_results), Toast.LENGTH_SHORT).show()
                    return@addOnSuccessListener
                }

                val placeId = response.autocompletePredictions.first().placeId

                val fetch = FetchPlaceRequest.newInstance(
                    placeId,
                    listOf(Place.Field.LOCATION, Place.Field.DISPLAY_NAME)
                )

                placesClient.fetchPlace(fetch)
                    .addOnSuccessListener {
                        val place = it.place
                        val location = place.location

                        if (location != null) {
                            moveToDestination(location)
                        }
                    }
            }
    }

    private fun moveToDestination(latLng: LatLng) {
        destination = latLng

        redrawMap()

        googleMap?.animateCamera(CameraUpdateFactory.newLatLngZoom(latLng, 14f))

        val origin = currentLocation ?: return

        viewModel.calculateRoute(
            origin.latitude,
            origin.longitude,
            latLng.latitude,
            latLng.longitude,
            BuildConfig.ROUTES_API_KEY
        )
    }

    private fun drawRoute(encoded: String) {
        val map = googleMap ?: return

        routePolyline?.remove()

        val points = PolyUtil.decode(encoded)

        routePolyline = map.addPolyline(
            PolylineOptions()
                .addAll(points)
                .width(12f)
        )
    }

    private fun checkLocationPermission() {
        if (ContextCompat.checkSelfPermission(requireContext(), Manifest.permission.ACCESS_FINE_LOCATION)
            == PackageManager.PERMISSION_GRANTED
        ) {
            enableLocation()
            moveToUserLocation()
        } else {
            locationPermissionLauncher.launch(Manifest.permission.ACCESS_FINE_LOCATION)
        }
    }

    private fun enableLocation() {
        if (ContextCompat.checkSelfPermission(requireContext(), Manifest.permission.ACCESS_FINE_LOCATION)
            == PackageManager.PERMISSION_GRANTED
        ) {
            googleMap?.isMyLocationEnabled = true
        }
    }

    private fun moveToUserLocation() {
        fusedLocationClient.lastLocation.addOnSuccessListener { loc ->
            loc?.let {
                val latLng = LatLng(it.latitude, it.longitude)
                currentLocation = latLng
                googleMap?.animateCamera(CameraUpdateFactory.newLatLngZoom(latLng, 12f))
            }
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}