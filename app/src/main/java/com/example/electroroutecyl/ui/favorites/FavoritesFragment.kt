package com.example.electroroutecyl.ui.favorites

import android.app.AlertDialog
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.Toast
import androidx.fragment.app.Fragment
import com.example.electroroutecyl.R
import com.example.electroroutecyl.data.model.SavedPlace
import com.example.electroroutecyl.data.repository.SavedPlaceRepository
import com.example.electroroutecyl.databinding.FragmentFavoritesBinding
import com.example.electroroutecyl.ui.map.MapFragment

class FavoritesFragment : Fragment() {

    private var _binding: FragmentFavoritesBinding? = null
    private val binding get() = _binding!!

    private val repository = SavedPlaceRepository()

    private lateinit var adapter: ArrayAdapter<String>
    private var savedPlaces: List<SavedPlace> = emptyList()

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
        loadSavedPlaces()
    }

    private fun setupList() {
        adapter = ArrayAdapter(requireContext(), android.R.layout.simple_list_item_1)
        binding.listSavedPlaces.adapter = adapter

        binding.listSavedPlaces.setOnItemClickListener { _, _, position, _ ->
            val place = savedPlaces[position]
            showPlaceOptions(place)
        }
    }

    private fun loadSavedPlaces() {
        repository.getSavedPlaces(
            onSuccess = { places ->
                savedPlaces = places
                renderSavedPlaces()
            },
            onError = { error ->
                Toast.makeText(requireContext(), error, Toast.LENGTH_SHORT).show()
            }
        )
    }

    private fun renderSavedPlaces() {
        adapter.clear()

        if (savedPlaces.isEmpty()) {
            binding.tvEmptyFavorites.visibility = View.VISIBLE
            binding.listSavedPlaces.visibility = View.GONE
            return
        }

        binding.tvEmptyFavorites.visibility = View.GONE
        binding.listSavedPlaces.visibility = View.VISIBLE

        val items = savedPlaces.map { place ->
            formatSavedPlace(place)
        }

        adapter.addAll(items)
    }

    private fun formatSavedPlace(place: SavedPlace): String {
        val typeText = getReadablePlaceType(place.tipo)

        val coordinatesText = getString(
            R.string.place_coordinates_format,
            place.latitud,
            place.longitud
        )

        return if (place.direccion.isBlank()) {
            "${place.nombre}\n$typeText · $coordinatesText"
        } else {
            "${place.nombre}\n$typeText · ${place.direccion}"
        }
    }

    private fun getReadablePlaceType(type: String): String {
        return when (type.uppercase()) {
            "HOME" -> getString(R.string.place_type_home)
            "WORK" -> getString(R.string.place_type_work)
            else -> getString(R.string.place_type_other)
        }
    }

    private fun showPlaceOptions(place: SavedPlace) {
        val options = arrayOf(
            getString(R.string.use_place_as_destination),
            getString(R.string.delete_action)
        )

        AlertDialog.Builder(requireContext())
            .setTitle(place.nombre)
            .setItems(options) { _, which ->
                when (which) {
                    0 -> openPlaceInMap(place)
                    1 -> confirmDeletePlace(place)
                }
            }
            .show()
    }

    private fun openPlaceInMap(place: SavedPlace) {
        parentFragmentManager.beginTransaction()
            .replace(
                R.id.mainFragmentContainer,
                MapFragment.newInstance(
                    lat = place.latitud,
                    lng = place.longitud,
                    name = place.nombre
                )
            )
            .addToBackStack(null)
            .commit()
    }

    private fun confirmDeletePlace(place: SavedPlace) {
        AlertDialog.Builder(requireContext())
            .setTitle(R.string.delete_place_title)
            .setMessage(getString(R.string.delete_place_message, place.nombre))
            .setPositiveButton(R.string.delete_action) { _, _ ->
                deletePlace(place)
            }
            .setNegativeButton(R.string.cancel_action, null)
            .show()
    }

    private fun deletePlace(place: SavedPlace) {
        repository.deletePlace(
            placeId = place.id,
            onSuccess = {
                Toast.makeText(
                    requireContext(),
                    getString(R.string.saved_place_deleted),
                    Toast.LENGTH_SHORT
                ).show()

                loadSavedPlaces()
            },
            onError = { error ->
                Toast.makeText(requireContext(), error, Toast.LENGTH_SHORT).show()
            }
        )
    }

    override fun onResume() {
        super.onResume()
        loadSavedPlaces()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}