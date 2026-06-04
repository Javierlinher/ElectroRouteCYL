package com.example.electroroutecyl.ui.vehicles

import android.app.AlertDialog
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.EditText
import android.widget.ListView
import android.widget.TextView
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
import com.google.android.material.button.MaterialButton

/**
 * Pantalla que lista, selecciona y administra los vehículos del usuario.
 */
class VehiclesFragment : Fragment() {

    private var _binding: FragmentVehiclesBinding? = null
    private val binding get() = _binding!!

    private val viewModel: VehiclesViewModel by viewModels()

    private lateinit var adapter: ArrayAdapter<String>
    private var vehicleList: List<Vehicle> = emptyList()
    private var currentVehicleId: String? = null
    private var catalogVehicles: List<CatalogVehicle> = emptyList()

    /**
     * Infla el binding de la pantalla y devuelve su vista raíz.
     */
    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentVehiclesBinding.inflate(inflater, container, false)
        return binding.root
    }

    /**
     * Configura listeners, observadores y datos iniciales de la vista.
     */
    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        setupList()
        setupListeners()
        setupResultListener()
        observeViewModel()

        viewModel.loadData(requireContext())
    }

    /**
     * Configura el adaptador de la lista de vehículos del usuario.
     */
    private fun setupList() {
        adapter = object : ArrayAdapter<String>(
            requireContext(),
            android.R.layout.simple_list_item_1
        ) {

            /**
             * Crea o reutiliza la fila visual de una lista de la pantalla.
             */
            override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
                val view = super.getView(position, convertView, parent)

                val textView = view.findViewById<TextView>(android.R.id.text1)
                val vehicle = vehicleList.getOrNull(position)
                val isCurrentVehicle = vehicle?.id == currentVehicleId

                textView.setTextColor(Color.parseColor("#111111"))
                textView.textSize = 15f
                textView.setPadding(20, 18, 20, 18)

                if (isCurrentVehicle) {
                    textView.setTypeface(null, Typeface.BOLD)
                } else {
                    textView.setTypeface(null, Typeface.NORMAL)
                }

                return view
            }
        }

        binding.listVehicles.adapter = adapter
    }

    /**
     * Configura los listeners de botones y acciones principales.
     */
    private fun setupListeners() {
        binding.btnAddVehicle.setOnClickListener {
            showAddVehicleOptions()
        }

        binding.listVehicles.setOnItemClickListener { _, _, position, _ ->
            val vehicle = vehicleList[position]
            showVehicleOptions(vehicle)
        }
    }

    /**
     * Escucha resultados de creación o edición de vehículos.
     */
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
                    ?: getString(R.string.connector_ccs_combo_2)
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

    /**
     * Observa los LiveData del ViewModel y actualiza la pantalla.
     */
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

    /**
     * Actualiza la lista mostrando vehículos propios y seleccionado actual.
     */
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

            getString(
                R.string.vehicle_list_item_connector_format,
                baseText,
                vehicle.conectorCarga,
                vehicle.potenciaCargaKw
            )
        }

        adapter.addAll(items)
    }

    /**
     * Muestra opciones para crear vehículo manualmente o desde catálogo.
     */
    private fun showAddVehicleOptions() {
        val dialogView = layoutInflater.inflate(R.layout.dialog_add_vehicle_options, null)

        val tvClose = dialogView.findViewById<TextView>(R.id.tvCloseAddVehicleDialog)
        val btnAddFromCatalog =
            dialogView.findViewById<MaterialButton>(R.id.btnAddFromCatalogDialog)
        val btnCreateVehicle =
            dialogView.findViewById<MaterialButton>(R.id.btnCreateVehicleDialog)

        val dialog = AlertDialog.Builder(requireContext())
            .setView(dialogView)
            .create()

        tvClose.setOnClickListener {
            dialog.dismiss()
        }

        btnAddFromCatalog.setOnClickListener {
            dialog.dismiss()
            showCatalogVehiclesDialog()
        }

        btnCreateVehicle.setOnClickListener {
            dialog.dismiss()
            (activity as? MainActivity)?.openAddVehicle()
        }

        dialog.setOnShowListener {
            dialog.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        }

        dialog.show()
    }

    /**
     * Muestra el catálogo local para añadir un vehículo al usuario.
     */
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
        val tvClose = dialogView.findViewById<TextView>(R.id.tvCloseCatalogDialog)

        var filteredVehicles = catalogVehicles.toList()

        val listAdapter = object : ArrayAdapter<CatalogVehicle>(
            requireContext(),
            0,
            filteredVehicles.toMutableList()
        ) {

            /**
             * Crea o reutiliza la fila visual de una lista de la pantalla.
             */
            override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
                val view = convertView ?: layoutInflater.inflate(
                    R.layout.item_catalog_vehicle_dialog,
                    parent,
                    false
                )

                val tvName = view.findViewById<TextView>(R.id.tvCatalogVehicleName)
                val tvInfo = view.findViewById<TextView>(R.id.tvCatalogVehicleInfo)

                val vehicle = getItem(position)

                if (vehicle != null) {
                    tvName.text = vehicle.nombre
                    tvInfo.text = getString(
                        R.string.catalog_vehicle_info_format,
                        vehicle.autonomiaElectricaKm,
                        vehicle.consumoElectricoKwh100km
                    )
                }

                return view
            }
        }

        listView.adapter = listAdapter

        val dialog = AlertDialog.Builder(requireContext())
            .setView(dialogView)
            .create()

        tvClose.setOnClickListener {
            dialog.dismiss()
        }

        listView.setOnItemClickListener { _, _, position, _ ->
            val selected = listAdapter.getItem(position) ?: return@setOnItemClickListener
            viewModel.addVehicleFromCatalog(selected, requireContext())
            dialog.dismiss()
        }

        etSearch.addTextChangedListener(object : TextWatcher {

            /**
             * Mantiene sin cambios el estado previo del campo de búsqueda.
             */
            override fun beforeTextChanged(
                s: CharSequence?,
                start: Int,
                count: Int,
                after: Int
            ) = Unit

            /**
             * Programa sugerencias mientras el usuario escribe una búsqueda.
             */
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
                listAdapter.addAll(filteredVehicles)
                listAdapter.notifyDataSetChanged()
            }

            /**
             * Finaliza el ciclo de edición del campo sin acciones adicionales.
             */
            override fun afterTextChanged(s: Editable?) = Unit
        })

        dialog.setOnShowListener {
            dialog.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        }

        dialog.show()
    }

    /**
     * Formatea marca, modelo y autonomía del vehículo de catálogo.
     */
    private fun formatCatalogVehicle(vehicle: CatalogVehicle): String {
        return getString(
            R.string.catalog_vehicle_item_format,
            vehicle.nombre,
            vehicle.autonomiaElectricaKm,
            vehicle.consumoElectricoKwh100km
        )
    }

    /**
     * Muestra acciones de selección, edición y borrado para un vehículo.
     */
    private fun showVehicleOptions(vehicle: Vehicle) {
        val dialogView = layoutInflater.inflate(R.layout.dialog_vehicle_options, null)

        val tvTitle = dialogView.findViewById<TextView>(R.id.tvVehicleOptionsTitle)
        val tvClose = dialogView.findViewById<TextView>(R.id.tvCloseVehicleOptionsDialog)
        val btnSelect = dialogView.findViewById<MaterialButton>(R.id.btnSelectVehicleDialog)
        val btnEdit = dialogView.findViewById<MaterialButton>(R.id.btnEditVehicleDialog)
        val btnDelete = dialogView.findViewById<MaterialButton>(R.id.btnDeleteVehicleDialog)

        tvTitle.text = vehicle.nombreVisible

        val dialog = AlertDialog.Builder(requireContext())
            .setView(dialogView)
            .create()

        tvClose.setOnClickListener {
            dialog.dismiss()
        }

        btnSelect.setOnClickListener {
            if (blockVehicleChangesIfRouteActive()) {
                return@setOnClickListener
            }

            dialog.dismiss()
            viewModel.selectVehicle(vehicle.id)
        }

        btnEdit.setOnClickListener {
            if (blockVehicleChangesIfRouteActive()) {
                return@setOnClickListener
            }

            dialog.dismiss()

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

        btnDelete.setOnClickListener {
            if (blockVehicleChangesIfRouteActive()) {
                return@setOnClickListener
            }

            dialog.dismiss()
            confirmDelete(vehicle)
        }

        dialog.setOnShowListener {
            dialog.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        }

        dialog.show()
    }

    /**
     * Impide cambiar vehículos mientras el mapa mantiene una ruta activa.
     */
    private fun blockVehicleChangesIfRouteActive(): Boolean {
        val routeActive = (activity as? MainActivity)?.hasActiveMapRoute() == true

        if (routeActive) {
            Toast.makeText(
                requireContext(),
                getString(R.string.vehicle_change_blocked_active_route),
                Toast.LENGTH_SHORT
            ).show()
        }

        return routeActive
    }

    /**
     * Solicita confirmación antes de eliminar el elemento seleccionado.
     */
    private fun confirmDelete(vehicle: Vehicle) {
        val dialogView = layoutInflater.inflate(R.layout.dialog_delete_vehicle, null)

        val tvClose = dialogView.findViewById<TextView>(R.id.tvCloseDeleteVehicleDialog)
        val tvMessage = dialogView.findViewById<TextView>(R.id.tvDeleteVehicleMessage)
        val btnConfirm =
            dialogView.findViewById<MaterialButton>(R.id.btnConfirmDeleteVehicleDialog)
        val btnCancel =
            dialogView.findViewById<MaterialButton>(R.id.btnCancelDeleteVehicleDialog)

        tvMessage.text = getString(R.string.delete_vehicle_message, vehicle.nombreVisible)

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
            dialog.dismiss()
            viewModel.deleteVehicle(vehicle.id, requireContext())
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
        super.onDestroyView()
        _binding = null
    }
}
