package com.example.electroroutecyl.ui.home

import android.app.AlertDialog
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import com.example.electroroutecyl.MainActivity
import com.example.electroroutecyl.R
import com.example.electroroutecyl.data.model.RouteInfo
import com.example.electroroutecyl.databinding.FragmentHomeBinding
import com.example.electroroutecyl.viewmodel.HomeViewModel
import com.google.android.material.bottomnavigation.BottomNavigationView
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class HomeFragment : Fragment() {

    private var _binding: FragmentHomeBinding? = null
    private val binding get() = _binding!!

    private val viewModel: HomeViewModel by viewModels()

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentHomeBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        setupListeners()
        observeViewModel()
        viewModel.loadHomeData()
    }

    private fun setupListeners() {
        binding.btnGoToMap.setOnClickListener {
            (activity as? MainActivity)
                ?.findViewById<BottomNavigationView>(R.id.bottomNavigation)
                ?.selectedItemId = R.id.menu_map
        }

        binding.btnAllRoutes.setOnClickListener {
            requireActivity().supportFragmentManager.beginTransaction()
                .replace(
                    R.id.mainFragmentContainer,
                    com.example.electroroutecyl.ui.routes.RoutesFragment()
                )
                .addToBackStack(null)
                .commit()
        }
    }

    private fun observeViewModel() {
        viewModel.userName.observe(viewLifecycleOwner) { userName ->
            binding.tvGreeting.text = getString(R.string.home_greeting_format, userName)
        }

        viewModel.currentVehicle.observe(viewLifecycleOwner) { vehicle ->
            if (vehicle == null) {
                binding.layoutVehicleInfo.visibility = View.GONE
                binding.tvNoVehicle.visibility = View.VISIBLE
            } else {
                binding.layoutVehicleInfo.visibility = View.VISIBLE
                binding.tvNoVehicle.visibility = View.GONE

                binding.tvVehicleName.text = vehicle.nombreVisible
                binding.tvVehicleBrandModel.text = getString(
                    R.string.vehicle_brand_model_format,
                    vehicle.marca,
                    vehicle.modelo
                )
                binding.tvBatteryValue.text = getString(
                    R.string.vehicle_battery_value_format,
                    vehicle.bateriaMaximaKwh
                )
                binding.tvConsumptionValue.text = getString(
                    R.string.vehicle_consumption_value_format,
                    vehicle.consumoMedioKwh100km
                )
            }
        }

        viewModel.estimatedRangeText.observe(viewLifecycleOwner) { rangeText ->
            binding.tvRangeValue.text = rangeText
        }

        viewModel.recentRoutes.observe(viewLifecycleOwner) { routes ->
            renderRecentRoutes(routes)
        }

        viewModel.message.observe(viewLifecycleOwner) { message ->
            Toast.makeText(requireContext(), message, Toast.LENGTH_SHORT).show()
        }
    }

    private fun renderRecentRoutes(routes: List<RouteInfo>) {
        binding.layoutRecentRoutesList.removeAllViews()

        if (routes.isEmpty()) {
            binding.tvRecentRoutesPlaceholder.visibility = View.VISIBLE
            binding.layoutRecentRoutesList.visibility = View.GONE
            return
        }

        binding.tvRecentRoutesPlaceholder.visibility = View.GONE
        binding.layoutRecentRoutesList.visibility = View.VISIBLE

        routes.forEach { route ->
            val routeView = TextView(requireContext()).apply {
                text = getRouteHistoryTitle(route)
                textSize = 16f
                setPadding(0, 12, 0, 12)
                isClickable = true
                isFocusable = true

                setOnClickListener {
                    showSavedRouteDialog(route)
                }
            }

            binding.layoutRecentRoutesList.addView(
                routeView,
                LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                )
            )
        }
    }

    private fun showSavedRouteDialog(route: RouteInfo) {
        if (route.destinoLatitud == 0.0 && route.destinoLongitud == 0.0) {
            Toast.makeText(
                requireContext(),
                getString(R.string.saved_route_invalid_destination),
                Toast.LENGTH_SHORT
            ).show()
            return
        }

        val destination = getDisplayRouteName(
            name = route.destinoNombre,
            fallback = getString(R.string.route_destination_unknown)
        )

        AlertDialog.Builder(requireContext())
            .setTitle(getRouteHistoryTitle(route))
            .setMessage(
                getString(
                    R.string.saved_route_dialog_message,
                    destination
                )
            )
            .setPositiveButton(R.string.saved_route_go_action) { _, _ ->
                (activity as? MainActivity)?.openMapWithDestination(
                    lat = route.destinoLatitud,
                    lng = route.destinoLongitud,
                    name = destination
                )
            }
            .setNegativeButton(R.string.cancel_action, null)
            .show()
    }

    private fun getRouteHistoryTitle(route: RouteInfo): String {
        return getString(
            R.string.route_history_title_format,
            formatRouteDate(route.fechaGuardado)
        )
    }

    private fun getDisplayRouteName(name: String?, fallback: String): String {
        val cleanName = name.orEmpty().trim()

        if (cleanName.isBlank()) {
            return fallback
        }

        val lowerName = cleanName.lowercase(Locale.getDefault())

        return when (lowerName) {
            "origen", "origin" -> getString(R.string.route_origin_unknown)
            "destino", "destination" -> getString(R.string.route_destination_unknown)
            else -> cleanName
        }
    }

    private fun formatRouteDate(timestamp: Long): String {
        return SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault())
            .format(Date(timestamp))
    }

    override fun onResume() {
        super.onResume()
        viewModel.loadHomeData()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}