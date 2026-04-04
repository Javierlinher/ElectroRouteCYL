package com.example.electroroutecyl.ui.vehicles

import android.os.Bundle
import android.text.InputType
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.core.os.bundleOf
import androidx.fragment.app.Fragment
import androidx.fragment.app.setFragmentResult
import com.example.electroroutecyl.R
import com.example.electroroutecyl.databinding.FragmentAddEditVehicleBinding

class AddEditVehicleFragment : Fragment() {

    private var _binding: FragmentAddEditVehicleBinding? = null
    private val binding get() = _binding!!

    private var vehicleId: String? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        vehicleId = arguments?.getString(ARG_VEHICLE_ID)
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentAddEditVehicleBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        setupInputs()
        loadArguments()
        setupListeners()
    }

    private fun setupInputs() {
        binding.etBattery.inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL
        binding.etConsumption.inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL
    }

    private fun loadArguments() {
        binding.tvTitle.text = if (vehicleId == null) {
            getString(R.string.add_vehicle_title)
        } else {
            getString(R.string.edit_vehicle_title)
        }

        binding.etName.setText(arguments?.getString(ARG_NOMBRE_VISIBLE).orEmpty())
        binding.etBrand.setText(arguments?.getString(ARG_MARCA).orEmpty())
        binding.etModel.setText(arguments?.getString(ARG_MODELO).orEmpty())

        val battery = arguments?.getDouble(ARG_BATERIA_MAXIMA_KWH, 0.0) ?: 0.0
        val consumption = arguments?.getDouble(ARG_CONSUMO_MEDIO_KWH_100KM, 0.0) ?: 0.0

        if (battery > 0.0) binding.etBattery.setText(battery.toString())
        if (consumption > 0.0) binding.etConsumption.setText(consumption.toString())
    }

    private fun setupListeners() {
        binding.btnSave.setOnClickListener {
            saveVehicle()
        }
    }

    private fun saveVehicle() {
        val nombreVisible = binding.etName.text.toString().trim()
        val marca = binding.etBrand.text.toString().trim()
        val modelo = binding.etModel.text.toString().trim()
        val bateriaTexto = binding.etBattery.text.toString().trim()
        val consumoTexto = binding.etConsumption.text.toString().trim()

        if (nombreVisible.isBlank() || marca.isBlank() || modelo.isBlank()
            || bateriaTexto.isBlank() || consumoTexto.isBlank()
        ) {
            Toast.makeText(requireContext(), getString(R.string.complete_all_fields), Toast.LENGTH_SHORT).show()
            return
        }

        val bateria = bateriaTexto.toDoubleOrNull()
        val consumo = consumoTexto.toDoubleOrNull()

        if (bateria == null || consumo == null) {
            Toast.makeText(requireContext(), getString(R.string.invalid_numeric_values), Toast.LENGTH_SHORT).show()
            return
        }

        setFragmentResult(
            REQUEST_KEY,
            bundleOf(
                BUNDLE_KEY_ID to (vehicleId ?: ""),
                BUNDLE_KEY_NOMBRE_VISIBLE to nombreVisible,
                BUNDLE_KEY_MARCA to marca,
                BUNDLE_KEY_MODELO to modelo,
                BUNDLE_KEY_BATERIA to bateria,
                BUNDLE_KEY_CONSUMO to consumo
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

        const val BUNDLE_KEY_ID = "bundle_id"
        const val BUNDLE_KEY_NOMBRE_VISIBLE = "bundle_nombre_visible"
        const val BUNDLE_KEY_MARCA = "bundle_marca"
        const val BUNDLE_KEY_MODELO = "bundle_modelo"
        const val BUNDLE_KEY_BATERIA = "bundle_bateria"
        const val BUNDLE_KEY_CONSUMO = "bundle_consumo"

        private const val ARG_VEHICLE_ID = "arg_vehicle_id"
        private const val ARG_NOMBRE_VISIBLE = "arg_nombre_visible"
        private const val ARG_MARCA = "arg_marca"
        private const val ARG_MODELO = "arg_modelo"
        private const val ARG_BATERIA_MAXIMA_KWH = "arg_bateria_maxima_kwh"
        private const val ARG_CONSUMO_MEDIO_KWH_100KM = "arg_consumo_medio_kwh_100km"

        fun newInstance(
            vehicleId: String?,
            nombreVisible: String = "",
            marca: String = "",
            modelo: String = "",
            bateriaMaximaKwh: Double = 0.0,
            consumoMedioKwh100km: Double = 0.0
        ): AddEditVehicleFragment {
            return AddEditVehicleFragment().apply {
                arguments = Bundle().apply {
                    putString(ARG_VEHICLE_ID, vehicleId)
                    putString(ARG_NOMBRE_VISIBLE, nombreVisible)
                    putString(ARG_MARCA, marca)
                    putString(ARG_MODELO, modelo)
                    putDouble(ARG_BATERIA_MAXIMA_KWH, bateriaMaximaKwh)
                    putDouble(ARG_CONSUMO_MEDIO_KWH_100KM, consumoMedioKwh100km)
                }
            }
        }
    }
}