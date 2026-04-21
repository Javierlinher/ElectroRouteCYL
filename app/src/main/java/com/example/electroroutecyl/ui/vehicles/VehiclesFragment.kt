package com.example.electroroutecyl.ui.vehicles

import android.app.AlertDialog
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.fragment.app.setFragmentResultListener
import androidx.fragment.app.viewModels
import com.example.electroroutecyl.MainActivity
import com.example.electroroutecyl.R
import com.example.electroroutecyl.data.model.CatalogVehicle
import com.example.electroroutecyl.data.model.Vehicle
import com.example.electroroutecyl.databinding.FragmentVehiclesBinding
import com.example.electroroutecyl.viewmodel.VehiclesViewModel

class VehiclesFragment : Fragment() {

    private var _binding: FragmentVehiclesBinding? = null
    private val binding get() = _binding!!

    private val viewModel: VehiclesViewModel by viewModels()

    private lateinit var adapter: ArrayAdapter<String>
    private var vehicleList: List<Vehicle> = emptyList()
    private var currentVehicleId: String? = null
    private var catalogVehicles: List<CatalogVehicle> = emptyList()

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentVehiclesBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        setupList()
        setupListeners()
        setupResultListener()
        observeViewModel()

        viewModel.loadData(requireContext())
    }

    private fun setupList() {
        adapter = ArrayAdapter(requireContext(), android.R.layout.simple_list_item_1)
        binding.listVehicles.adapter = adapter
    }

    private fun setupListeners() {
        binding.btnAddVehicle.setOnClickListener {
            showAddVehicleOptions()
        }

        binding.listVehicles.setOnItemClickListener { _, _, position, _ ->
            val vehicle = vehicleList[position]
            showVehicleOptions(vehicle)
        }
    }

    private fun setupResultListener() {
        setFragmentResultListener(AddEditVehicleFragment.REQUEST_KEY) { _, bundle ->
            val id = bundle.getString(AddEditVehicleFragment.BUNDLE_KEY_ID).orEmpty()
            val nombreVisible = bundle.getString(AddEditVehicleFragment.BUNDLE_KEY_NOMBRE_VISIBLE).orEmpty()
            val marca = bundle.getString(AddEditVehicleFragment.BUNDLE_KEY_MARCA).orEmpty()
            val modelo = bundle.getString(AddEditVehicleFragment.BUNDLE_KEY_MODELO).orEmpty()
            val bateria = bundle.getDouble(AddEditVehicleFragment.BUNDLE_KEY_BATERIA, 0.0)
            val consumo = bundle.getDouble(AddEditVehicleFragment.BUNDLE_KEY_CONSUMO, 0.0)

            val vehicle = Vehicle(
                id = id,
                nombreVisible = nombreVisible,
                marca = marca,
                modelo = modelo,
                bateriaMaximaKwh = bateria,
                consumoMedioKwh100km = consumo,
                esPersonalizado = true,
                catalogVehicleId = null
            )

            if (vehicle.id.isBlank()) {
                viewModel.addVehicle(vehicle, requireContext())
            } else {
                viewModel.updateVehicle(vehicle, requireContext())
            }
        }
    }

    private fun observeViewModel() {
        viewModel.vehicles.observe(viewLifecycleOwner) { vehicles ->
            vehicleList = vehicles
            renderVehicleList()
        }

        viewModel.catalogVehicles.observe(viewLifecycleOwner) {
            catalogVehicles = it
        }

        viewModel.currentVehicleId.observe(viewLifecycleOwner) { id ->
            currentVehicleId = id
            renderVehicleList()
        }

        viewModel.message.observe(viewLifecycleOwner) { message ->
            Toast.makeText(requireContext(), message, Toast.LENGTH_SHORT).show()
        }
    }

    private fun renderVehicleList() {
        adapter.clear()

        val items = vehicleList.map { vehicle ->
            val isCurrent = vehicle.id == currentVehicleId
            if (isCurrent) {
                getString(
                    R.string.vehicle_list_item_current_format,
                    vehicle.nombreVisible,
                    vehicle.marca,
                    vehicle.modelo
                )
            } else {
                getString(
                    R.string.vehicle_list_item_format,
                    vehicle.nombreVisible,
                    vehicle.marca,
                    vehicle.modelo
                )
            }
        }

        adapter.addAll(items)
    }

    private fun showAddVehicleOptions() {
        val options = arrayOf(
            getString(R.string.add_vehicle_from_catalog),
            getString(R.string.add_vehicle_manual)
        )

        AlertDialog.Builder(requireContext())
            .setTitle(R.string.add_vehicle_title)
            .setItems(options) { _, which ->
                when (which) {
                    0 -> showCatalogVehiclesDialog()
                    1 -> (activity as? MainActivity)?.openAddVehicle()
                }
            }
            .show()
    }

    private fun showCatalogVehiclesDialog() {
        if (catalogVehicles.isEmpty()) {
            Toast.makeText(
                requireContext(),
                getString(R.string.catalog_empty_message),
                Toast.LENGTH_SHORT
            ).show()
            return
        }

        val items = catalogVehicles.map {
            getString(
                R.string.catalog_vehicle_item_format,
                it.nombre,
                it.autonomiaElectricaKm,
                it.consumoElectricoKwh100km
            )
        }.toTypedArray()

        AlertDialog.Builder(requireContext())
            .setTitle(R.string.select_catalog_vehicle_title)
            .setItems(items) { _, which ->
                val selected = catalogVehicles[which]
                viewModel.addVehicleFromCatalog(selected, requireContext())
            }
            .show()
    }

    private fun showVehicleOptions(vehicle: Vehicle) {
        val options = arrayOf(
            getString(R.string.vehicle_option_select),
            getString(R.string.vehicle_option_edit),
            getString(R.string.vehicle_option_delete)
        )

        AlertDialog.Builder(requireContext())
            .setTitle(vehicle.nombreVisible)
            .setItems(options) { _, which ->
                when (which) {
                    0 -> viewModel.selectVehicle(vehicle.id)
                    1 -> {
                        if (!vehicle.esPersonalizado) {
                            Toast.makeText(
                                requireContext(),
                                getString(R.string.catalog_vehicle_edit_warning),
                                Toast.LENGTH_SHORT
                            ).show()
                        }

                        (activity as? MainActivity)?.openEditVehicle(
                            vehicleId = vehicle.id,
                            nombreVisible = vehicle.nombreVisible,
                            marca = vehicle.marca,
                            modelo = vehicle.modelo,
                            bateriaMaximaKwh = vehicle.bateriaMaximaKwh,
                            consumoMedioKwh100km = vehicle.consumoMedioKwh100km
                        )
                    }
                    2 -> confirmDelete(vehicle)
                }
            }
            .show()
    }

    private fun confirmDelete(vehicle: Vehicle) {
        AlertDialog.Builder(requireContext())
            .setTitle(R.string.delete_vehicle_title)
            .setMessage(getString(R.string.delete_vehicle_message, vehicle.nombreVisible))
            .setPositiveButton(R.string.delete_action) { _, _ ->
                viewModel.deleteVehicle(vehicle.id, requireContext())
            }
            .setNegativeButton(R.string.cancel_action, null)
            .show()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}