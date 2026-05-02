package com.example.electroroutecyl.ui.vehicles

import android.app.AlertDialog
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.EditText
import android.widget.ListView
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
            val nombreVisible =
                bundle.getString(AddEditVehicleFragment.BUNDLE_KEY_NOMBRE_VISIBLE).orEmpty()
            val marca = bundle.getString(AddEditVehicleFragment.BUNDLE_KEY_MARCA).orEmpty()
            val modelo = bundle.getString(AddEditVehicleFragment.BUNDLE_KEY_MODELO).orEmpty()
            val bateria = bundle.getDouble(AddEditVehicleFragment.BUNDLE_KEY_BATERIA, 0.0)
            val consumo = bundle.getDouble(AddEditVehicleFragment.BUNDLE_KEY_CONSUMO, 0.0)
            val conectorCarga =
                bundle.getString(AddEditVehicleFragment.BUNDLE_KEY_CONECTOR_CARGA)
                    ?: "CCS Combo 2"
            val potenciaCargaKw =
                bundle.getDouble(AddEditVehicleFragment.BUNDLE_KEY_POTENCIA_CARGA_KW, 50.0)

            val vehicle = Vehicle(
                id = id,
                nombreVisible = nombreVisible,
                marca = marca,
                modelo = modelo,
                bateriaMaximaKwh = bateria,
                consumoMedioKwh100km = consumo,
                esPersonalizado = true,
                catalogVehicleId = null,
                conectorCarga = conectorCarga,
                potenciaCargaKw = potenciaCargaKw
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
            if (!message.isNullOrBlank()) {
                Toast.makeText(requireContext(), message, Toast.LENGTH_SHORT).show()
                viewModel.clearMessage()
            }
        }
    }

    private fun renderVehicleList() {
        adapter.clear()

        val items = vehicleList.map { vehicle ->
            val baseText = if (vehicle.id == currentVehicleId) {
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

            "$baseText\n${vehicle.conectorCarga} · ${vehicle.potenciaCargaKw} kW"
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

        val dialogView = layoutInflater.inflate(R.layout.dialog_catalog_vehicles, null)
        val etSearch = dialogView.findViewById<EditText>(R.id.etSearchCatalogVehicle)
        val listView = dialogView.findViewById<ListView>(R.id.listCatalogVehicles)

        var filteredVehicles = catalogVehicles.toList()

        val listAdapter = ArrayAdapter(
            requireContext(),
            android.R.layout.simple_list_item_1,
            filteredVehicles.map { formatCatalogVehicle(it) }
        )

        listView.adapter = listAdapter

        val dialog = AlertDialog.Builder(requireContext())
            .setTitle(R.string.select_catalog_vehicle_title)
            .setView(dialogView)
            .setNegativeButton(R.string.cancel_action, null)
            .create()

        listView.setOnItemClickListener { _, _, position, _ ->
            if (filteredVehicles.isEmpty()) return@setOnItemClickListener

            val selected = filteredVehicles[position]
            viewModel.addVehicleFromCatalog(selected, requireContext())
            dialog.dismiss()
        }

        etSearch.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(
                s: CharSequence?,
                start: Int,
                count: Int,
                after: Int
            ) = Unit

            override fun onTextChanged(
                s: CharSequence?,
                start: Int,
                before: Int,
                count: Int
            ) {
                val query = s?.toString().orEmpty().trim().lowercase()

                filteredVehicles = if (query.isBlank()) {
                    catalogVehicles
                } else {
                    catalogVehicles.filter { vehicle ->
                        vehicle.nombre.lowercase().contains(query) ||
                                vehicle.marca.lowercase().contains(query) ||
                                vehicle.modelo.lowercase().contains(query)
                    }
                }

                listAdapter.clear()

                if (filteredVehicles.isEmpty()) {
                    listAdapter.add(getString(R.string.catalog_no_results))
                } else {
                    listAdapter.addAll(filteredVehicles.map { formatCatalogVehicle(it) })
                }

                listAdapter.notifyDataSetChanged()
            }

            override fun afterTextChanged(s: Editable?) = Unit
        })

        dialog.show()
    }

    private fun formatCatalogVehicle(vehicle: CatalogVehicle): String {
        return getString(
            R.string.catalog_vehicle_item_format,
            vehicle.nombre,
            vehicle.autonomiaElectricaKm,
            vehicle.consumoElectricoKwh100km
        )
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
                            consumoMedioKwh100km = vehicle.consumoMedioKwh100km,
                            conectorCarga = vehicle.conectorCarga,
                            potenciaCargaKw = vehicle.potenciaCargaKw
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