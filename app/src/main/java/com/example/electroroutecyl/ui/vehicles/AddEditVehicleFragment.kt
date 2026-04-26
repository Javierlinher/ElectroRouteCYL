package com.example.electroroutecyl.ui.vehicles

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import androidx.core.os.bundleOf
import androidx.fragment.app.Fragment
import androidx.fragment.app.setFragmentResult
import com.example.electroroutecyl.R
import com.example.electroroutecyl.databinding.FragmentAddEditVehicleBinding

class AddEditVehicleFragment : Fragment() {

    private var _binding: FragmentAddEditVehicleBinding? = null
    private val binding get() = _binding!!

    private val connectorValues = listOf(
        "CCS Combo 2",
        "Type 2 / Mennekes",
        "CHAdeMO"
    )

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentAddEditVehicleBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        setupConnectorSpinner()
        loadArguments()
        setupButtons()
    }

    private fun setupConnectorSpinner() {
        val connectorLabels = listOf(
            getString(R.string.connector_ccs_combo_2),
            getString(R.string.connector_type_2),
            getString(R.string.connector_chademo)
        )

        val adapter = ArrayAdapter(
            requireContext(),
            android.R.layout.simple_spinner_dropdown_item,
            connectorLabels
        )

        binding.spinnerVehicleConnector.adapter = adapter
    }

    private fun loadArguments() {
        val vehicleId = arguments?.getString(ARG_ID).orEmpty()

        if (vehicleId.isBlank()) {
            binding.tvAddEditVehicleTitle.text = getString(R.string.add_vehicle_title)
        } else {
            binding.tvAddEditVehicleTitle.text = getString(R.string.edit_vehicle_title)
        }

        binding.etVehicleName.setText(arguments?.getString(ARG_NOMBRE_VISIBLE).orEmpty())
        binding.etVehicleBrand.setText(arguments?.getString(ARG_MARCA).orEmpty())
        binding.etVehicleModel.setText(arguments?.getString(ARG_MODELO).orEmpty())

        val battery = arguments?.getDouble(ARG_BATERIA, 0.0) ?: 0.0
        val consumption = arguments?.getDouble(ARG_CONSUMO, 0.0) ?: 0.0
        val chargingPower = arguments?.getDouble(ARG_POTENCIA_CARGA_KW, 50.0) ?: 50.0

        if (battery > 0.0) {
            binding.etVehicleBattery.setText(battery.toString())
        }

        if (consumption > 0.0) {
            binding.etVehicleConsumption.setText(consumption.toString())
        }

        if (chargingPower > 0.0) {
            binding.etVehicleChargingPower.setText(chargingPower.toString())
        } else {
            binding.etVehicleChargingPower.setText("50.0")
        }

        val connector = arguments?.getString(ARG_CONECTOR_CARGA).orEmpty()
        selectConnector(connector)
    }

    private fun selectConnector(connector: String) {
        val normalized = connector.lowercase()

        val position = when {
            normalized.contains("chademo") -> 2
            normalized.contains("type") || normalized.contains("mennekes") -> 1
            else -> 0
        }

        binding.spinnerVehicleConnector.setSelection(position)
    }

    private fun setupButtons() {
        binding.btnSaveVehicle.setOnClickListener {
            saveVehicle()
        }

        binding.btnCancelVehicle.setOnClickListener {
            parentFragmentManager.popBackStack()
        }
    }

    private fun saveVehicle() {
        val id = arguments?.getString(ARG_ID).orEmpty()

        val nombreVisible = binding.etVehicleName.text.toString().trim()
        val marca = binding.etVehicleBrand.text.toString().trim()
        val modelo = binding.etVehicleModel.text.toString().trim()
        val bateriaText = binding.etVehicleBattery.text.toString().trim()
        val consumoText = binding.etVehicleConsumption.text.toString().trim()
        val potenciaCargaText = binding.etVehicleChargingPower.text.toString().trim()

        if (
            nombreVisible.isBlank() ||
            marca.isBlank() ||
            modelo.isBlank() ||
            bateriaText.isBlank() ||
            consumoText.isBlank() ||
            potenciaCargaText.isBlank()
        ) {
            binding.etVehicleName.error = getString(R.string.complete_all_fields)
            return
        }

        val bateria = bateriaText.toDoubleOrNull()
        val consumo = consumoText.toDoubleOrNull()
        val potenciaCargaKw = potenciaCargaText.toDoubleOrNull()

        if (bateria == null || bateria <= 0.0 || consumo == null || consumo <= 0.0) {
            binding.etVehicleBattery.error = getString(R.string.invalid_numeric_values)
            return
        }

        if (potenciaCargaKw == null || potenciaCargaKw <= 0.0) {
            binding.etVehicleChargingPower.error = getString(R.string.invalid_charging_power)
            return
        }

        val conectorCarga = connectorValues[binding.spinnerVehicleConnector.selectedItemPosition]

        setFragmentResult(
            REQUEST_KEY,
            bundleOf(
                BUNDLE_KEY_ID to id,
                BUNDLE_KEY_NOMBRE_VISIBLE to nombreVisible,
                BUNDLE_KEY_MARCA to marca,
                BUNDLE_KEY_MODELO to modelo,
                BUNDLE_KEY_BATERIA to bateria,
                BUNDLE_KEY_CONSUMO to consumo,
                BUNDLE_KEY_CONECTOR_CARGA to conectorCarga,
                BUNDLE_KEY_POTENCIA_CARGA_KW to potenciaCargaKw
            )
        )

        parentFragmentManager.popBackStack()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    companion object {
        const val REQUEST_KEY = "add_edit_vehicle_request"

        const val BUNDLE_KEY_ID = "bundle_key_id"
        const val BUNDLE_KEY_NOMBRE_VISIBLE = "bundle_key_nombre_visible"
        const val BUNDLE_KEY_MARCA = "bundle_key_marca"
        const val BUNDLE_KEY_MODELO = "bundle_key_modelo"
        const val BUNDLE_KEY_BATERIA = "bundle_key_bateria"
        const val BUNDLE_KEY_CONSUMO = "bundle_key_consumo"
        const val BUNDLE_KEY_CONECTOR_CARGA = "bundle_key_conector_carga"
        const val BUNDLE_KEY_POTENCIA_CARGA_KW = "bundle_key_potencia_carga_kw"

        private const val ARG_ID = "arg_id"
        private const val ARG_NOMBRE_VISIBLE = "arg_nombre_visible"
        private const val ARG_MARCA = "arg_marca"
        private const val ARG_MODELO = "arg_modelo"
        private const val ARG_BATERIA = "arg_bateria"
        private const val ARG_CONSUMO = "arg_consumo"
        private const val ARG_CONECTOR_CARGA = "arg_conector_carga"
        private const val ARG_POTENCIA_CARGA_KW = "arg_potencia_carga_kw"

        fun newInstance(
            vehicleId: String = "",
            nombreVisible: String = "",
            marca: String = "",
            modelo: String = "",
            bateriaMaximaKwh: Double = 0.0,
            consumoMedioKwh100km: Double = 0.0,
            conectorCarga: String = "CCS Combo 2",
            potenciaCargaKw: Double = 50.0
        ): AddEditVehicleFragment {
            return AddEditVehicleFragment().apply {
                arguments = bundleOf(
                    ARG_ID to vehicleId,
                    ARG_NOMBRE_VISIBLE to nombreVisible,
                    ARG_MARCA to marca,
                    ARG_MODELO to modelo,
                    ARG_BATERIA to bateriaMaximaKwh,
                    ARG_CONSUMO to consumoMedioKwh100km,
                    ARG_CONECTOR_CARGA to conectorCarga,
                    ARG_POTENCIA_CARGA_KW to potenciaCargaKw
                )
            }
        }
    }
}