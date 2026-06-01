package com.example.electroroutecyl.ui.vehicles

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.EditText
import androidx.core.os.bundleOf
import androidx.fragment.app.Fragment
import androidx.fragment.app.setFragmentResult
import com.example.electroroutecyl.R
import com.example.electroroutecyl.databinding.FragmentAddEditVehicleBinding

/**
 * Pantalla para crear o editar un vehículo eléctrico del usuario.
 */
class AddEditVehicleFragment : Fragment() {

    private var _binding: FragmentAddEditVehicleBinding? = null
    private val binding get() = _binding!!

    private val connectorValues = listOf(
        "CCS Combo 2",
        "Type 2 / Mennekes",
        "CHAdeMO"
    )

    /**
     * Infla el binding de la pantalla y devuelve su vista raíz.
     */
    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentAddEditVehicleBinding.inflate(inflater, container, false)
        return binding.root
    }

    /**
     * Configura listeners, observadores y datos iniciales de la vista.
     */
    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        setupConnectorSpinner()
        loadArguments()
        setupButtons()
    }

    /**
     * Configura el selector de conectores compatibles del vehículo.
     */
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

    /**
     * Carga los argumentos recibidos para editar el elemento seleccionado.
     */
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

    /**
     * Selecciona en el formulario el conector del vehículo indicado.
     */
    private fun selectConnector(connector: String) {
        val normalized = connector.lowercase()

        val position = when {
            normalized.contains("chademo") -> 2
            normalized.contains("type") || normalized.contains("mennekes") -> 1
            else -> 0
        }

        binding.spinnerVehicleConnector.setSelection(position)
    }

    /**
     * Configura los listeners de los botones principales del mapa.
     */
    private fun setupButtons() {
        binding.btnSaveVehicle.setOnClickListener {
            saveVehicle()
        }

        binding.btnCancelVehicle.setOnClickListener {
            parentFragmentManager.popBackStack()
        }
    }

    /**
     * Valida y guarda el vehículo creado o editado por el usuario.
     */
    private fun saveVehicle() {
        clearInputErrors()

        val id = arguments?.getString(ARG_ID).orEmpty()

        val nombreVisible = binding.etVehicleName.text.toString().trim()
        val marca = binding.etVehicleBrand.text.toString().trim()
        val modelo = binding.etVehicleModel.text.toString().trim()
        val bateriaText = binding.etVehicleBattery.text.toString().trim()
        val consumoText = binding.etVehicleConsumption.text.toString().trim()
        val potenciaCargaText = binding.etVehicleChargingPower.text.toString().trim()

        if (nombreVisible.isBlank()) {
            showFieldError(binding.etVehicleName, getString(R.string.complete_all_fields))
            return
        }

        if (marca.isBlank()) {
            showFieldError(binding.etVehicleBrand, getString(R.string.complete_all_fields))
            return
        }

        if (modelo.isBlank()) {
            showFieldError(binding.etVehicleModel, getString(R.string.complete_all_fields))
            return
        }

        if (bateriaText.isBlank()) {
            showFieldError(binding.etVehicleBattery, getString(R.string.complete_all_fields))
            return
        }

        if (consumoText.isBlank()) {
            showFieldError(binding.etVehicleConsumption, getString(R.string.complete_all_fields))
            return
        }

        if (potenciaCargaText.isBlank()) {
            showFieldError(binding.etVehicleChargingPower, getString(R.string.complete_all_fields))
            return
        }

        val bateria = parseDecimalNumber(bateriaText)
        val consumo = parseDecimalNumber(consumoText)
        val potenciaCargaKw = parseDecimalNumber(potenciaCargaText)

        if (bateria == null) {
            showFieldError(binding.etVehicleBattery, getString(R.string.invalid_numeric_values))
            return
        }

        if (consumo == null) {
            showFieldError(binding.etVehicleConsumption, getString(R.string.invalid_numeric_values))
            return
        }

        if (potenciaCargaKw == null) {
            showFieldError(binding.etVehicleChargingPower, getString(R.string.invalid_charging_power))
            return
        }

        if (bateria < MIN_BATTERY_KWH || bateria > MAX_BATTERY_KWH) {
            showFieldError(
                binding.etVehicleBattery,
                getString(R.string.vehicle_battery_range_error)
            )
            return
        }

        if (consumo < MIN_CONSUMPTION_KWH_100KM || consumo > MAX_CONSUMPTION_KWH_100KM) {
            showFieldError(
                binding.etVehicleConsumption,
                getString(R.string.vehicle_consumption_range_error)
            )
            return
        }

        if (potenciaCargaKw < MIN_CHARGING_POWER_KW || potenciaCargaKw > MAX_CHARGING_POWER_KW) {
            showFieldError(
                binding.etVehicleChargingPower,
                getString(R.string.vehicle_charging_power_range_error)
            )
            return
        }

        val estimatedRangeKm = calculateEstimatedRangeKm(
            batteryKwh = bateria,
            consumptionKwh100Km = consumo
        )

        if (estimatedRangeKm < MIN_ESTIMATED_RANGE_KM || estimatedRangeKm > MAX_ESTIMATED_RANGE_KM) {
            showFieldError(
                binding.etVehicleConsumption,
                getString(R.string.vehicle_estimated_range_error)
            )
            return
        }

        val connectorPosition = binding.spinnerVehicleConnector.selectedItemPosition
        val conectorCarga = connectorValues.getOrElse(connectorPosition) {
            connectorValues.first()
        }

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

    /**
     * Convierte texto decimal del formulario a número válido.
     */
    private fun parseDecimalNumber(text: String): Double? {
        val normalizedText = text.replace(",", ".")
        val value = normalizedText.toDoubleOrNull() ?: return null

        if (value.isNaN() || value.isInfinite()) {
            return null
        }

        return value
    }

    /**
     * Estima autonomía usando batería, consumo y degradación del vehículo.
     */
    private fun calculateEstimatedRangeKm(
        batteryKwh: Double,
        consumptionKwh100Km: Double
    ): Double {
        if (consumptionKwh100Km <= 0.0) {
            return 0.0
        }

        return batteryKwh / consumptionKwh100Km * 100.0
    }

    /**
     * Limpia errores de los campos del formulario de vehículo.
     */
    private fun clearInputErrors() {
        binding.etVehicleName.error = null
        binding.etVehicleBrand.error = null
        binding.etVehicleModel.error = null
        binding.etVehicleBattery.error = null
        binding.etVehicleConsumption.error = null
        binding.etVehicleChargingPower.error = null
    }

    /**
     * Muestra un error en el campo de vehículo correspondiente.
     */
    private fun showFieldError(field: EditText, message: String) {
        field.error = message
        field.requestFocus()
    }

    /**
     * Libera el binding para evitar referencias a vistas destruidas.
     */
    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    /**
     * Agrupa claves de argumentos y métodos de creación del fragmento.
     */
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

        private const val MIN_BATTERY_KWH = 20.0
        private const val MAX_BATTERY_KWH = 130.0

        private const val MIN_CONSUMPTION_KWH_100KM = 10.0
        private const val MAX_CONSUMPTION_KWH_100KM = 30.0

        private const val MIN_CHARGING_POWER_KW = 2.0
        private const val MAX_CHARGING_POWER_KW = 350.0

        private const val MIN_ESTIMATED_RANGE_KM = 120.0
        private const val MAX_ESTIMATED_RANGE_KM = 800.0

        /**
         * Crea el fragmento con los argumentos necesarios para abrirlo.
         */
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
