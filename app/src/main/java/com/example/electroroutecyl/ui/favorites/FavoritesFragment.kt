package com.example.electroroutecyl.ui.favorites

import android.app.AlertDialog
import android.os.Bundle
import android.view.*
import android.widget.*
import androidx.fragment.app.Fragment
import com.example.electroroutecyl.MainActivity
import com.example.electroroutecyl.R
import com.example.electroroutecyl.data.model.SavedPlace
import com.example.electroroutecyl.data.repository.SavedPlaceRepository
import com.example.electroroutecyl.ui.map.MapFragment

class FavoritesFragment : Fragment() {

    private lateinit var listView: ListView
    private lateinit var tvEmpty: TextView

    private val repo = SavedPlaceRepository()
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

        loadPlaces()

        listView.setOnItemClickListener { _, _, position, _ ->
            showDetailDialog(places[position])
        }
    }

    private fun loadPlaces() {
        repo.getSavedPlaces(
            onSuccess = {
                places = it.toMutableList()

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
            },
            onError = {
                Toast.makeText(requireContext(), it, Toast.LENGTH_SHORT).show()
            }
        )
    }

    // 🔥 DETALLE COMPLETO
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

    // 🔥 IR AL MAPA (IMPORTANTE)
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
                val newName = input.text.toString()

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