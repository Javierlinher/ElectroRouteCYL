package com.example.electroroutecyl.ui.map

import android.Manifest
import android.app.AlertDialog
import android.content.pm.PackageManager
import android.os.Bundle
import android.view.*
import android.widget.*
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import com.example.electroroutecyl.BuildConfig
import com.example.electroroutecyl.R
import com.example.electroroutecyl.data.model.*
import com.example.electroroutecyl.databinding.FragmentMapBinding
import com.example.electroroutecyl.viewmodel.MapViewModel
import com.google.android.gms.location.LocationServices
import com.google.android.gms.maps.*
import com.google.android.gms.maps.model.*
import com.google.android.libraries.places.api.Places
import com.google.android.libraries.places.api.model.Place
import com.google.android.libraries.places.api.net.*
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
        registerForActivityResult(ActivityResultContracts.RequestPermission()) {}

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = FragmentMapBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {

        placesClient = Places.createClient(requireContext())

        val mapFragment = childFragmentManager.findFragmentById(R.id.mapContainer) as SupportMapFragment
        mapFragment.getMapAsync(this)

        setupSearch()
        setupButtons()
        observeViewModel()

        // 🔥 ESTO ES LO QUE FALTABA
        viewModel.loadInitialData()
    }

    private fun setupButtons() {

        binding.btnMyLocation.setOnClickListener {
            moveToUserLocation()
        }

        binding.btnCalculateRoute.setOnClickListener {
            showRouteDialog()
        }

        binding.btnSaveRoute.setOnClickListener {
            viewModel.saveCurrentRoute()
        }
    }

    private fun setupSearch() {
        binding.etSearch.setOnEditorActionListener { _, _, _ ->
            val query = binding.etSearch.text.toString()
            searchPlace(query)
            true
        }
    }

    private fun searchPlace(query: String) {
        val request = FindAutocompletePredictionsRequest.builder()
            .setQuery(query)
            .build()

        placesClient.findAutocompletePredictions(request)
            .addOnSuccessListener {
                if (it.autocompletePredictions.isEmpty()) return@addOnSuccessListener

                val placeId = it.autocompletePredictions.first().placeId

                val fetchRequest = FetchPlaceRequest.newInstance(
                    placeId,
                    listOf(Place.Field.LOCATION, Place.Field.DISPLAY_NAME)
                )

                placesClient.fetchPlace(fetchRequest)
                    .addOnSuccessListener { response ->
                        val place = response.place
                        val loc = place.location ?: return@addOnSuccessListener

                        destination = loc
                        destinationTitle = place.displayName ?: getString(R.string.destination_default_name)

                        googleMap?.addMarker(
                            MarkerOptions().position(loc).title(destinationTitle)
                        )

                        googleMap?.animateCamera(CameraUpdateFactory.newLatLngZoom(loc, 14f))
                    }
            }
    }

    private fun showRouteDialog() {

        val origin = currentLocation
        val dest = destination

        if (origin == null || dest == null) {
            Toast.makeText(requireContext(), "Selecciona origen y destino", Toast.LENGTH_SHORT).show()
            return
        }

        val view = layoutInflater.inflate(R.layout.dialog_route_options, null)
        val etBattery = view.findViewById<EditText>(R.id.etBatteryPercent)
        val spinner = view.findViewById<Spinner>(R.id.spinnerRouteType)

        spinner.adapter = ArrayAdapter(
            requireContext(),
            android.R.layout.simple_spinner_dropdown_item,
            listOf(
                getString(R.string.route_type_city),
                getString(R.string.route_type_mixed),
                getString(R.string.route_type_highway)
            )
        )

        AlertDialog.Builder(requireContext())
            .setTitle(getString(R.string.route_options_title))
            .setView(view)
            .setPositiveButton(getString(R.string.calculate_route_action)) { _, _ ->

                val battery = etBattery.text.toString().toIntOrNull() ?: 100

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
            .show()
    }

    override fun onMapReady(map: GoogleMap) {
        googleMap = map
        moveToUserLocation()
    }

    private fun moveToUserLocation() {
        if (ContextCompat.checkSelfPermission(requireContext(), Manifest.permission.ACCESS_FINE_LOCATION)
            == PackageManager.PERMISSION_GRANTED
        ) {
            fusedLocationClient.lastLocation.addOnSuccessListener {
                it?.let {
                    val latLng = LatLng(it.latitude, it.longitude)
                    currentLocation = latLng
                    googleMap?.moveCamera(CameraUpdateFactory.newLatLngZoom(latLng, 12f))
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
                binding.tvVehicleSummary.text =
                    "${vehicle.nombreVisible} · ${vehicle.bateriaMaximaKwh} kWh · ${vehicle.consumoMedioKwh100km} kWh/100km"
            }
        }

        viewModel.routePolyline.observe(viewLifecycleOwner) {
            val points = PolyUtil.decode(it)
            googleMap?.addPolyline(PolylineOptions().addAll(points).width(10f))
        }

        viewModel.routeCalculation.observe(viewLifecycleOwner) {
            binding.cardRouteInfo.visibility = View.VISIBLE

            binding.tvDistanceDuration.text = "${it.distanceKm} km · ${it.durationMin} min"
            binding.tvTemperatureValue.text = "Media: ${it.averageTemperature}°C"
            binding.tvAdjustedConsumptionValue.text = "${it.adjustedConsumption}"
            binding.tvEstimatedRangeValue.text = "${it.estimatedRangeKm} km"
            binding.tvArrivalBatteryValue.text = "${it.estimatedArrivalBatteryPercent}%"
        }

        viewModel.message.observe(viewLifecycleOwner) {
            Toast.makeText(requireContext(), it, Toast.LENGTH_SHORT).show()
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}