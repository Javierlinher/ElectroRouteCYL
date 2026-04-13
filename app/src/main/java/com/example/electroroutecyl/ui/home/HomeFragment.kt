package com.example.electroroutecyl.ui.home

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import com.example.electroroutecyl.MainActivity
import com.example.electroroutecyl.R
import com.example.electroroutecyl.databinding.FragmentHomeBinding
import com.example.electroroutecyl.viewmodel.HomeViewModel
import com.google.android.material.bottomnavigation.BottomNavigationView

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
            if (routes.isEmpty()) {
                binding.tvRecentRoutesPlaceholder.visibility = View.VISIBLE
                binding.tvRecentRoutesList.visibility = View.GONE
            } else {
                binding.tvRecentRoutesPlaceholder.visibility = View.GONE
                binding.tvRecentRoutesList.visibility = View.VISIBLE

                val text = routes.joinToString("\n\n") { route ->
                    getString(
                        R.string.home_route_item_format,
                        route.origenNombre,
                        route.destinoNombre,
                        route.distanciaKm,
                        route.duracionMin
                    )
                }

                binding.tvRecentRoutesList.text = text
            }
        }

        viewModel.message.observe(viewLifecycleOwner) { message ->
            Toast.makeText(requireContext(), message, Toast.LENGTH_SHORT).show()
        }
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