package com.example.electroroutecyl.ui.favorites

import android.os.Bundle
import android.text.InputType
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.Toast
import androidx.core.os.bundleOf
import androidx.fragment.app.Fragment
import androidx.fragment.app.setFragmentResult
import com.example.electroroutecyl.R
import com.example.electroroutecyl.databinding.FragmentAddEditPlaceBinding

/**
 * Pantalla para crear o editar un lugar favorito del usuario.
 */
class AddEditPlaceFragment : Fragment() {

    private var _binding: FragmentAddEditPlaceBinding? = null
    private val binding get() = _binding!!

    private var placeId: String? = null

    /**
     * Inicializa la pantalla y prepara sus datos principales.
     */
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        placeId = arguments?.getString(ARG_PLACE_ID)
    }

    /**
     * Infla el binding de la pantalla y devuelve su vista raíz.
     */
    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentAddEditPlaceBinding.inflate(inflater, container, false)
        return binding.root
    }

    /**
     * Configura listeners, observadores y datos iniciales de la vista.
     */
    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        setupInputs()
        setupSpinner()
        loadArguments()
        setupListeners()
    }

    /**
     * Inicializa campos del formulario con valores por defecto o existentes.
     */
    private fun setupInputs() {
        binding.etLatitude.inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL or InputType.TYPE_NUMBER_FLAG_SIGNED
        binding.etLongitude.inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL or InputType.TYPE_NUMBER_FLAG_SIGNED
    }

    /**
     * Configura el selector de tipo de lugar favorito.
     */
    private fun setupSpinner() {
        val items = listOf(
            getString(R.string.place_type_home),
            getString(R.string.place_type_work),
            getString(R.string.place_type_other)
        )

        binding.spinnerPlaceType.adapter = ArrayAdapter(
            requireContext(),
            android.R.layout.simple_spinner_dropdown_item,
            items
        )
    }

    /**
     * Carga los argumentos recibidos para editar el elemento seleccionado.
     */
    private fun loadArguments() {
        binding.tvTitle.text = if (placeId == null) {
            getString(R.string.add_place_title)
        } else {
            getString(R.string.edit_place_title)
        }

        binding.etName.setText(arguments?.getString(ARG_NOMBRE).orEmpty())
        binding.etAddress.setText(arguments?.getString(ARG_DIRECCION).orEmpty())

        val latitud = arguments?.getDouble(ARG_LATITUD, 0.0) ?: 0.0
        val longitud = arguments?.getDouble(ARG_LONGITUD, 0.0) ?: 0.0

        if (latitud != 0.0) binding.etLatitude.setText(latitud.toString())
        if (longitud != 0.0) binding.etLongitude.setText(longitud.toString())

        when (arguments?.getString(ARG_TIPO).orEmpty()) {
            "CASA" -> binding.spinnerPlaceType.setSelection(0)
            "TRABAJO" -> binding.spinnerPlaceType.setSelection(1)
            else -> binding.spinnerPlaceType.setSelection(2)
        }
    }

    /**
     * Configura los listeners de botones y acciones principales.
     */
    private fun setupListeners() {
        binding.btnSave.setOnClickListener {
            savePlace()
        }
    }

    /**
     * Valida el formulario y guarda el lugar favorito.
     */
    private fun savePlace() {
        val nombre = binding.etName.text.toString().trim()
        val direccion = binding.etAddress.text.toString().trim()
        val latitudTexto = binding.etLatitude.text.toString().trim()
        val longitudTexto = binding.etLongitude.text.toString().trim()

        if (nombre.isBlank() || latitudTexto.isBlank() || longitudTexto.isBlank()) {
            Toast.makeText(requireContext(), getString(R.string.complete_all_fields), Toast.LENGTH_SHORT).show()
            return
        }

        val latitud = latitudTexto.toDoubleOrNull()
        val longitud = longitudTexto.toDoubleOrNull()

        if (latitud == null || longitud == null) {
            Toast.makeText(requireContext(), getString(R.string.invalid_numeric_values), Toast.LENGTH_SHORT).show()
            return
        }

        val tipo = when (binding.spinnerPlaceType.selectedItemPosition) {
            0 -> "CASA"
            1 -> "TRABAJO"
            else -> "OTRO"
        }

        setFragmentResult(
            REQUEST_KEY,
            bundleOf(
                BUNDLE_KEY_ID to (placeId ?: ""),
                BUNDLE_KEY_NOMBRE to nombre,
                BUNDLE_KEY_TIPO to tipo,
                BUNDLE_KEY_LATITUD to latitud,
                BUNDLE_KEY_LONGITUD to longitud,
                BUNDLE_KEY_DIRECCION to direccion
            )
        )

        parentFragmentManager.popBackStack()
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
        const val REQUEST_KEY = "add_edit_place_request"

        const val BUNDLE_KEY_ID = "bundle_place_id"
        const val BUNDLE_KEY_NOMBRE = "bundle_place_nombre"
        const val BUNDLE_KEY_TIPO = "bundle_place_tipo"
        const val BUNDLE_KEY_LATITUD = "bundle_place_latitud"
        const val BUNDLE_KEY_LONGITUD = "bundle_place_longitud"
        const val BUNDLE_KEY_DIRECCION = "bundle_place_direccion"

        private const val ARG_PLACE_ID = "arg_place_id"
        private const val ARG_NOMBRE = "arg_nombre"
        private const val ARG_TIPO = "arg_tipo"
        private const val ARG_LATITUD = "arg_latitud"
        private const val ARG_LONGITUD = "arg_longitud"
        private const val ARG_DIRECCION = "arg_direccion"

        /**
         * Crea el fragmento con los argumentos necesarios para abrirlo.
         */
        fun newInstance(
            placeId: String?,
            nombre: String = "",
            tipo: String = "OTRO",
            latitud: Double = 0.0,
            longitud: Double = 0.0,
            direccion: String = ""
        ): AddEditPlaceFragment {
            return AddEditPlaceFragment().apply {
                arguments = Bundle().apply {
                    putString(ARG_PLACE_ID, placeId)
                    putString(ARG_NOMBRE, nombre)
                    putString(ARG_TIPO, tipo)
                    putDouble(ARG_LATITUD, latitud)
                    putDouble(ARG_LONGITUD, longitud)
                    putString(ARG_DIRECCION, direccion)
                }
            }
        }
    }
}
