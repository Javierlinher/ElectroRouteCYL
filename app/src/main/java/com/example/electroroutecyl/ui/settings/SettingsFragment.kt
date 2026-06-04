package com.example.electroroutecyl.ui.settings

import android.app.AlertDialog
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.os.Bundle
import android.text.InputType
import android.util.Patterns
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
import com.example.electroroutecyl.databinding.DialogUserProfileBinding
import com.example.electroroutecyl.databinding.FragmentSettingsBinding
import com.example.electroroutecyl.viewmodel.SettingsViewModel

/**
 * Pantalla de ajustes, perfil de usuario y preferencias de ruta.
 */
class SettingsFragment : Fragment() {

    private var _binding: FragmentSettingsBinding? = null
    private val binding get() = _binding!!

    private val viewModel: SettingsViewModel by viewModels()

    private var currentUserName: String = ""
    private var currentUserEmail: String = ""
    private var currentUsesGoogleProvider: Boolean = false
    private var currentUsesPasswordProvider: Boolean = false

    private val languageTags = listOf(
        LANGUAGE_SPANISH,
        LANGUAGE_ENGLISH_GB
    )

    /**
     * Infla el binding de la pantalla y devuelve su vista raíz.
     */
    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentSettingsBinding.inflate(inflater, container, false)
        return binding.root
    }

    /**
     * Configura listeners, observadores y datos iniciales de la vista.
     */
    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        setupInputs()
        setupConnectorSpinner()
        setupLanguageSpinner()
        setupListeners()
        observeViewModel()
        viewModel.loadData()
    }

    /**
     * Refresca ajustes y vehículo activo al volver a mostrar la pestaña.
     */
    override fun onHiddenChanged(hidden: Boolean) {
        super.onHiddenChanged(hidden)

        if (!hidden && _binding != null) {
            viewModel.loadData()
        }
    }

    /**
     * Inicializa campos del formulario con valores por defecto o existentes.
     */
    private fun setupInputs() {
        binding.etSafetyMargin.inputType = InputType.TYPE_CLASS_NUMBER
        binding.etDefaultPower.inputType =
            InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL
    }

    /**
     * Configura el selector de conectores compatibles del vehículo.
     */
    private fun setupConnectorSpinner() {
        val connectors = listOf(
            getString(R.string.connector_type_none),
            getString(R.string.connector_type_type2),
            getString(R.string.connector_type_ccs),
            getString(R.string.connector_type_chademo)
        )

        val adapter = ArrayAdapter(
            requireContext(),
            R.layout.item_spinner_blue,
            connectors
        )

        adapter.setDropDownViewResource(R.layout.item_spinner_blue_dropdown)
        binding.spinnerConnector.adapter = adapter
    }

    /**
     * Configura el selector de idioma de la aplicación.
     */
    private fun setupLanguageSpinner() {
        val languages = listOf(
            getString(R.string.language_spanish),
            getString(R.string.language_english)
        )

        val adapter = ArrayAdapter(
            requireContext(),
            R.layout.item_spinner_blue,
            languages
        )

        adapter.setDropDownViewResource(R.layout.item_spinner_blue_dropdown)
        binding.spinnerLanguage.adapter = adapter

        binding.spinnerLanguage.setSelection(getCurrentLanguagePosition())
    }

    /**
     * Configura los listeners de botones y acciones principales.
     */
    private fun setupListeners() {
        binding.btnUserProfile.setOnClickListener {
            showUserProfileDialog()
        }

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

    /**
     * Observa los LiveData del ViewModel y actualiza la pantalla.
     */
    private fun observeViewModel() {
        viewModel.userName.observe(viewLifecycleOwner) {
            currentUserName = it
        }

        viewModel.userEmail.observe(viewLifecycleOwner) {
            currentUserEmail = it
        }

        viewModel.usesGoogleProvider.observe(viewLifecycleOwner) {
            currentUsesGoogleProvider = it
        }

        viewModel.usesPasswordProvider.observe(viewLifecycleOwner) {
            currentUsesPasswordProvider = it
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

    /**
     * Muestra el diálogo para consultar y editar datos del perfil.
     */
    private fun showUserProfileDialog() {
        val dialogBinding = DialogUserProfileBinding.inflate(layoutInflater)
        val isGoogleOnlyAccount = currentUsesGoogleProvider && !currentUsesPasswordProvider

        dialogBinding.etProfileName.setText(currentUserName)
        dialogBinding.etProfileEmail.setText(currentUserEmail)

        configureProfileDialogForAccountType(
            dialogBinding = dialogBinding,
            isGoogleOnlyAccount = isGoogleOnlyAccount
        )

        val dialog = AlertDialog.Builder(requireContext())
            .setView(dialogBinding.root)
            .create()

        dialogBinding.tvCloseUserProfileDialog.setOnClickListener {
            dialog.dismiss()
        }

        dialogBinding.btnCancelUserProfile.setOnClickListener {
            dialog.dismiss()
        }

        dialogBinding.btnSaveUserProfile.setOnClickListener {
            val name = dialogBinding.etProfileName.text.toString().trim()
            val email = dialogBinding.etProfileEmail.text.toString().trim()
            val currentPassword = dialogBinding.etCurrentPassword.text.toString()
            val newPassword = dialogBinding.etNewPassword.text.toString()
            val confirmNewPassword = dialogBinding.etConfirmNewPassword.text.toString()

            clearProfileDialogErrors(dialogBinding)

            if (name.isBlank()) {
                dialogBinding.tilProfileName.error = getString(R.string.error_empty_name)
                return@setOnClickListener
            }

            if (email.isBlank()) {
                dialogBinding.tilProfileEmail.error = getString(R.string.error_empty_email)
                return@setOnClickListener
            }

            if (!Patterns.EMAIL_ADDRESS.matcher(email).matches()) {
                dialogBinding.tilProfileEmail.error = getString(R.string.error_invalid_email)
                return@setOnClickListener
            }

            val emailChanged = !email.equals(currentUserEmail, ignoreCase = true)
            val passwordChangeRequested =
                newPassword.isNotBlank() || confirmNewPassword.isNotBlank()

            if (isGoogleOnlyAccount && emailChanged) {
                dialogBinding.tilProfileEmail.error =
                    getString(R.string.error_google_email_cannot_be_changed)
                return@setOnClickListener
            }

            if (!isGoogleOnlyAccount && (emailChanged || passwordChangeRequested) && currentPassword.isBlank()) {
                dialogBinding.tilCurrentPassword.error =
                    getString(R.string.error_current_password_required)
                return@setOnClickListener
            }

            if (passwordChangeRequested) {
                if (newPassword.length < 6) {
                    dialogBinding.tilNewPassword.error =
                        getString(R.string.error_short_password)
                    return@setOnClickListener
                }

                if (newPassword != confirmNewPassword) {
                    dialogBinding.tilConfirmNewPassword.error =
                        getString(R.string.error_passwords_do_not_match)
                    return@setOnClickListener
                }
            }

            viewModel.updateUserProfile(
                nombreVisible = name,
                email = email,
                currentPassword = currentPassword,
                newPassword = newPassword,
                confirmNewPassword = confirmNewPassword
            )

            dialog.dismiss()
        }

        dialog.setOnShowListener {
            dialog.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        }

        dialog.show()
    }

    /**
     * Adapta los campos del perfil según sea cuenta Google o contraseña.
     */
    private fun configureProfileDialogForAccountType(
        dialogBinding: DialogUserProfileBinding,
        isGoogleOnlyAccount: Boolean
    ) {
        if (isGoogleOnlyAccount) {
            dialogBinding.tvProfileDescription.text =
                getString(R.string.profile_google_dialog_description)

            dialogBinding.tilProfileEmail.isEnabled = false
            dialogBinding.etProfileEmail.isEnabled = false
            dialogBinding.tilProfileEmail.helperText =
                getString(R.string.profile_google_email_locked)

            dialogBinding.tvProfileSecurityDescription.text =
                getString(R.string.profile_google_security_description)

            dialogBinding.tilCurrentPassword.visibility = View.GONE

            dialogBinding.tilNewPassword.hint =
                getString(R.string.profile_create_password_hint)

            dialogBinding.tilNewPassword.helperText =
                getString(R.string.profile_create_password_helper)
        } else {
            dialogBinding.tvProfileDescription.text =
                getString(R.string.profile_dialog_description)

            dialogBinding.tilProfileEmail.isEnabled = true
            dialogBinding.etProfileEmail.isEnabled = true
            dialogBinding.tilProfileEmail.helperText = null

            dialogBinding.tvProfileSecurityDescription.text =
                getString(R.string.profile_security_description)

            dialogBinding.tilCurrentPassword.visibility = View.VISIBLE

            dialogBinding.tilNewPassword.hint =
                getString(R.string.profile_new_password_hint)

            dialogBinding.tilNewPassword.helperText =
                getString(R.string.profile_new_password_helper)
        }
    }

    /**
     * Limpia errores visibles del diálogo de perfil.
     */
    private fun clearProfileDialogErrors(dialogBinding: DialogUserProfileBinding) {
        dialogBinding.tilProfileName.error = null
        dialogBinding.tilProfileEmail.error = null
        dialogBinding.tilCurrentPassword.error = null
        dialogBinding.tilNewPassword.error = null
        dialogBinding.tilConfirmNewPassword.error = null
    }

    /**
     * Valida y guarda preferencias de conectores, idioma y perfil.
     */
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

    /**
     * Devuelve la posición del idioma actual en el selector.
     */
    private fun getCurrentLanguagePosition(): Int {
        return when (getCurrentLanguageTag()) {
            LANGUAGE_ENGLISH_GB -> 1
            else -> 0
        }
    }

    /**
     * Obtiene la etiqueta del idioma seleccionado en ajustes.
     */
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

    /**
     * Aplica el idioma elegido y recrea la pantalla si cambia.
     */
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
        private const val LANGUAGE_SPANISH = "es"
        private const val LANGUAGE_ENGLISH_GB = "en-GB"
    }
}
