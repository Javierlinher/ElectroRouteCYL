package com.example.electroroutecyl.ui.favorites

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
import com.example.electroroutecyl.data.model.SavedPlace
import com.example.electroroutecyl.databinding.FragmentFavoritesBinding
import com.example.electroroutecyl.viewmodel.FavoritesViewModel

class FavoritesFragment : Fragment() {

    private var _binding: FragmentFavoritesBinding? = null
    private val binding get() = _binding!!

    private val viewModel: FavoritesViewModel by viewModels()

    private lateinit var adapter: ArrayAdapter<String>
    private var savedPlaceList: List<SavedPlace> = emptyList()

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentFavoritesBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        setupList()
        setupListeners()
        setupResultListener()
        observeViewModel()
        viewModel.loadPlaces()
    }

    private fun setupList() {
        adapter = ArrayAdapter(requireContext(), android.R.layout.simple_list_item_1)
        binding.listPlaces.adapter = adapter
    }

    private fun setupListeners() {
        binding.btnAddPlace.setOnClickListener {
            (activity as? MainActivity)?.openAddPlace()
        }

        binding.listPlaces.setOnItemClickListener { _, _, position, _ ->
            val place = savedPlaceList[position]
            showPlaceOptions(place)
        }
    }

    private fun setupResultListener() {
        setFragmentResultListener(AddEditPlaceFragment.REQUEST_KEY) { _, bundle ->
            val place = SavedPlace(
                id = bundle.getString(AddEditPlaceFragment.BUNDLE_KEY_ID).orEmpty(),
                nombre = bundle.getString(AddEditPlaceFragment.BUNDLE_KEY_NOMBRE).orEmpty(),
                tipo = bundle.getString(AddEditPlaceFragment.BUNDLE_KEY_TIPO).orEmpty(),
                latitud = bundle.getDouble(AddEditPlaceFragment.BUNDLE_KEY_LATITUD, 0.0),
                longitud = bundle.getDouble(AddEditPlaceFragment.BUNDLE_KEY_LONGITUD, 0.0),
                direccion = bundle.getString(AddEditPlaceFragment.BUNDLE_KEY_DIRECCION).orEmpty()
            )

            if (place.id.isBlank()) {
                viewModel.addPlace(place)
            } else {
                viewModel.updatePlace(place)
            }
        }
    }

    private fun observeViewModel() {
        viewModel.savedPlaces.observe(viewLifecycleOwner) { places ->
            savedPlaceList = places
            renderPlaces()
        }

        viewModel.message.observe(viewLifecycleOwner) { message ->
            Toast.makeText(requireContext(), message, Toast.LENGTH_SHORT).show()
        }
    }

    private fun renderPlaces() {
        adapter.clear()

        val items = savedPlaceList.map { place ->
            getString(
                R.string.place_list_item_format,
                place.nombre,
                place.tipo,
                place.direccion
            )
        }

        adapter.addAll(items)
    }

    private fun showPlaceOptions(place: SavedPlace) {
        val options = arrayOf(
            getString(R.string.place_option_edit),
            getString(R.string.place_option_delete)
        )

        AlertDialog.Builder(requireContext())
            .setTitle(place.nombre)
            .setItems(options) { _, which ->
                when (which) {
                    0 -> {
                        (activity as? MainActivity)?.openEditPlace(
                            placeId = place.id,
                            nombre = place.nombre,
                            tipo = place.tipo,
                            latitud = place.latitud,
                            longitud = place.longitud,
                            direccion = place.direccion
                        )
                    }
                    1 -> confirmDelete(place)
                }
            }
            .show()
    }

    private fun confirmDelete(place: SavedPlace) {
        AlertDialog.Builder(requireContext())
            .setTitle(R.string.delete_place_title)
            .setMessage(getString(R.string.delete_place_message, place.nombre))
            .setPositiveButton(R.string.delete_action) { _, _ ->
                viewModel.deletePlace(place.id)
            }
            .setNegativeButton(R.string.cancel_action, null)
            .show()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}