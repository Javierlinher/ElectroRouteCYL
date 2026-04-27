package com.example.electroroutecyl.ui.settings

import android.content.Intent
import android.os.Bundle
import android.text.InputType
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.Toast
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import com.example.electroroutecyl.AuthActivity
import com.example.electroroutecyl.R
import com.example.electroroutecyl.databinding.FragmentSettingsBinding
import com.example.electroroutecyl.viewmodel.SettingsViewModel

class SettingsFragment : Fragment() {

    private var _binding: FragmentSettingsBinding? = null
    private val binding get() = _binding!!

    private val viewModel: SettingsViewModel by viewModels()

    private val languageTags = listOf(
        LANGUAGE_SPANISH,
        LANGUAGE_ENGLISH_GB
    )

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentSettingsBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        setupInputs()
        setupConnectorSpinner()
        setupLanguageSpinner()
        setupListeners()
        observeViewModel()
        viewModel.loadData()
    }

    private fun setupInputs() {
        binding.etSafetyMargin.inputType = InputType.TYPE_CLASS_NUMBER
        binding.etDefaultPower.inputType =
            InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL
    }

    private fun setupConnectorSpinner() {
        val connectors = listOf(
            getString(R.string.connector_type_none),
            getString(R.string.connector_type_type2),
            getString(R.string.connector_type_ccs),
            getString(R.string.connector_type_chademo)
        )

        binding.spinnerConnector.adapter = ArrayAdapter(
            requireContext(),
            android.R.layout.simple_spinner_dropdown_item,
            connectors
        )
    }

    private fun setupLanguageSpinner() {
        val languages = listOf(
            getString(R.string.language_spanish),
            getString(R.string.language_english)
        )

        binding.spinnerLanguage.adapter = ArrayAdapter(
            requireContext(),
            android.R.layout.simple_spinner_dropdown_item,
            languages
        )

        binding.spinnerLanguage.setSelection(getCurrentLanguagePosition())
    }

    private fun setupListeners() {
        binding.btnSaveSettings.setOnClickListener {
            saveSettings()
        }

        binding.btnApplyLanguage.setOnClickListener {
            applySelectedLanguage()
        }

        binding.btnLogout.setOnClickListener {
            viewModel.logout()
        }
    }

    private fun observeViewModel() {
        viewModel.userName.observe(viewLifecycleOwner) {
            binding.tvUserName.text = it
        }

        viewModel.userEmail.observe(viewLifecycleOwner) {
            binding.tvUserEmail.text = it
        }

        viewModel.settings.observe(viewLifecycleOwner) { settings ->
            binding.etSafetyMargin.setText(settings.margenSeguridadBateria.toString())

            if (settings.potenciaCargaDefectoKw > 0.0) {
                binding.etDefaultPower.setText(settings.potenciaCargaDefectoKw.toString())
            } else {
                binding.etDefaultPower.setText("")
            }

            val connectorPosition = when (settings.conectorPreferido) {
                "TYPE2" -> 1
                "CCS" -> 2
                "CHADEMO" -> 3
                else -> 0
            }

            binding.spinnerConnector.setSelection(connectorPosition)
        }

        viewModel.currentVehicle.observe(viewLifecycleOwner) { vehicle ->
            if (vehicle == null) {
                binding.tvCurrentVehicle.text = getString(R.string.no_vehicle_selected)
            } else {
                binding.tvCurrentVehicle.text = getString(
                    R.string.settings_current_vehicle_format,
                    vehicle.nombreVisible
                )
            }
        }

        viewModel.message.observe(viewLifecycleOwner) {
            Toast.makeText(requireContext(), it, Toast.LENGTH_SHORT).show()
        }

        viewModel.logoutSuccess.observe(viewLifecycleOwner) { success ->
            if (success) {
                val intent = Intent(requireContext(), AuthActivity::class.java)
                intent.flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
                startActivity(intent)
            }
        }
    }

    private fun saveSettings() {
        val marginText = binding.etSafetyMargin.text.toString().trim()
        val powerText = binding.etDefaultPower.text.toString().trim()

        val margin = marginText.toIntOrNull()
        val power = powerText.toDoubleOrNull()

        if (margin == null || margin !in 0..100) {
            Toast.makeText(
                requireContext(),
                getString(R.string.invalid_safety_margin),
                Toast.LENGTH_SHORT
            ).show()
            return
        }

        if (power == null || power < 0.0) {
            Toast.makeText(
                requireContext(),
                getString(R.string.invalid_default_power),
                Toast.LENGTH_SHORT
            ).show()
            return
        }

        val connector = when (binding.spinnerConnector.selectedItemPosition) {
            1 -> "TYPE2"
            2 -> "CCS"
            3 -> "CHADEMO"
            else -> ""
        }

        viewModel.saveSettings(
            margenSeguridadBateria = margin,
            conectorPreferido = connector,
            potenciaCargaDefectoKw = power
        )
    }

    private fun getCurrentLanguagePosition(): Int {
        return when (getCurrentLanguageTag()) {
            LANGUAGE_ENGLISH_GB -> 1
            else -> 0
        }
    }

    private fun getCurrentLanguageTag(): String {
        val appLocales = AppCompatDelegate.getApplicationLocales()
        val selectedAppLanguage = appLocales[0]?.toLanguageTag().orEmpty()

        if (selectedAppLanguage.startsWith("en")) {
            return LANGUAGE_ENGLISH_GB
        }

        if (selectedAppLanguage.startsWith("es")) {
            return LANGUAGE_SPANISH
        }

        val systemLanguage = resources.configuration.locales[0]?.toLanguageTag().orEmpty()

        return if (systemLanguage.startsWith("en")) {
            LANGUAGE_ENGLISH_GB
        } else {
            LANGUAGE_SPANISH
        }
    }

    private fun applySelectedLanguage() {
        val selectedPosition = binding.spinnerLanguage.selectedItemPosition
        val selectedLanguageTag = languageTags[selectedPosition]
        val currentLanguageTag = getCurrentLanguageTag()

        if (currentLanguageTag == selectedLanguageTag) {
            Toast.makeText(
                requireContext(),
                getString(R.string.language_already_selected),
                Toast.LENGTH_SHORT
            ).show()
            return
        }

        val appLocale = LocaleListCompat.forLanguageTags(selectedLanguageTag)
        AppCompatDelegate.setApplicationLocales(appLocale)
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    companion object {
        private const val LANGUAGE_SPANISH = "es"
        private const val LANGUAGE_ENGLISH_GB = "en-GB"
    }
}