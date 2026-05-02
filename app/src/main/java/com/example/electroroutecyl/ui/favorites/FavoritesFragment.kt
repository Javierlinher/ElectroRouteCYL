package com.example.electroroutecyl.ui.favorites

import android.app.AlertDialog
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.EditText
import android.widget.ListView
import android.widget.TextView
import android.widget.Toast
import androidx.fragment.app.Fragment
import com.example.electroroutecyl.MainActivity
import com.example.electroroutecyl.R
import com.example.electroroutecyl.data.cache.AppSessionCache
import com.example.electroroutecyl.data.model.SavedPlace
import com.example.electroroutecyl.data.repository.SavedPlaceRepository
import com.example.electroroutecyl.ui.map.MapFragment
import com.google.firebase.auth.FirebaseAuth

class FavoritesFragment : Fragment() {

    private lateinit var listView: ListView
    private lateinit var tvEmpty: TextView

    private val repo = SavedPlaceRepository()
    private val auth = FirebaseAuth.getInstance()

    private var places: MutableList<SavedPlace> = mutableListOf()

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        return inflater.inflate(R.layout.fragment_favorites, container, false)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        listView = view.findViewById(R.id.listFavorites)
        tvEmpty = view.findViewById(R.id.tvEmptyFavorites)

        loadCachedPlaces()
        loadPlaces()

        listView.setOnItemClickListener { _, _, position, _ ->
            showDetailDialog(places[position])
        }
    }

    private fun loadCachedPlaces() {
        val uid = auth.currentUser?.uid

        if (!AppSessionCache.hasDataForUser(uid)) {
            return
        }

        if (AppSessionCache.savedPlaces.isNotEmpty()) {
            renderPlaces(AppSessionCache.savedPlaces)
        }
    }

    private fun loadPlaces() {
        repo.getSavedPlaces(
            onSuccess = {
                val sorted = it.sortedBy { place -> place.nombre.lowercase() }
                AppSessionCache.savedPlaces = sorted
                renderPlaces(sorted)
            },
            onError = {
                Toast.makeText(requireContext(), it, Toast.LENGTH_SHORT).show()
            }
        )
    }

    private fun renderPlaces(newPlaces: List<SavedPlace>) {
        places = newPlaces.toMutableList()

        if (places.isEmpty()) {
            tvEmpty.visibility = View.VISIBLE
            listView.visibility = View.GONE
        } else {
            tvEmpty.visibility = View.GONE
            listView.visibility = View.VISIBLE

            val names = places.map { it.nombre }

            listView.adapter = ArrayAdapter(
                requireContext(),
                android.R.layout.simple_list_item_1,
                names
            )
        }
    }

    private fun showDetailDialog(place: SavedPlace) {
        val message = """
${getString(R.string.place_name)}: ${place.nombre}

Lat: ${place.latitud}
Lng: ${place.longitud}
        """.trimIndent()

        AlertDialog.Builder(requireContext())
            .setTitle(getString(R.string.place_detail))
            .setMessage(message)
            .setPositiveButton(getString(R.string.go_to_map)) { _, _ ->
                openInMap(place)
            }
            .setNeutralButton(getString(R.string.edit)) { _, _ ->
                showEditDialog(place)
            }
            .setNegativeButton(getString(R.string.delete)) { _, _ ->
                showDeleteDialog(place)
            }
            .show()
    }

    private fun openInMap(place: SavedPlace) {
        val fragment = MapFragment.newInstance(
            place.latitud,
            place.longitud,
            place.nombre
        )

        (activity as? MainActivity)?.supportFragmentManager
            ?.beginTransaction()
            ?.replace(R.id.mainFragmentContainer, fragment)
            ?.addToBackStack(null)
            ?.commit()
    }

    private fun showEditDialog(place: SavedPlace) {
        val input = EditText(requireContext())
        input.setText(place.nombre)

        AlertDialog.Builder(requireContext())
            .setTitle(getString(R.string.edit_place))
            .setView(input)
            .setPositiveButton(getString(R.string.save)) { _, _ ->
                val newName = input.text.toString().trim()

                if (newName.isBlank()) {
                    Toast.makeText(
                        requireContext(),
                        getString(R.string.saved_place_empty_name),
                        Toast.LENGTH_SHORT
                    ).show()
                    return@setPositiveButton
                }

                val updated = place.copy(nombre = newName)

                repo.updatePlace(
                    updated,
                    onSuccess = {
                        Toast.makeText(requireContext(), "Actualizado", Toast.LENGTH_SHORT).show()
                        loadPlaces()
                    },
                    onError = {
                        Toast.makeText(requireContext(), it, Toast.LENGTH_SHORT).show()
                    }
                )
            }
            .setNegativeButton(getString(R.string.cancel), null)
            .show()
    }

    private fun showDeleteDialog(place: SavedPlace) {
        AlertDialog.Builder(requireContext())
            .setTitle(getString(R.string.delete_place))
            .setMessage(getString(R.string.delete_place_confirm, place.nombre))
            .setPositiveButton(getString(R.string.delete)) { _, _ ->
                repo.deletePlace(
                    place.id,
                    onSuccess = {
                        Toast.makeText(requireContext(), "Eliminado", Toast.LENGTH_SHORT).show()
                        loadPlaces()
                    },
                    onError = {
                        Toast.makeText(requireContext(), it, Toast.LENGTH_SHORT).show()
                    }
                )
            }
            .setNegativeButton(getString(R.string.cancel), null)
            .show()
    }
}