package com.example.electroroutecyl.ui.favorites

import android.app.AlertDialog
import android.graphics.drawable.ColorDrawable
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
import com.google.android.material.button.MaterialButton
import com.google.firebase.auth.FirebaseAuth

/**
 * Pantalla que lista y gestiona los lugares favoritos guardados.
 */
class FavoritesFragment : Fragment() {

    private lateinit var listView: ListView
    private lateinit var tvEmpty: TextView

    private val repo = SavedPlaceRepository()
    private val auth = FirebaseAuth.getInstance()

    private var places: MutableList<SavedPlace> = mutableListOf()

    /**
     * Infla el binding de la pantalla y devuelve su vista raíz.
     */
    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        return inflater.inflate(R.layout.fragment_favorites, container, false)
    }

    /**
     * Configura listeners, observadores y datos iniciales de la vista.
     */
    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        listView = view.findViewById(R.id.listFavorites)
        tvEmpty = view.findViewById(R.id.tvEmptyFavorites)

        loadCachedPlaces()
        loadPlaces()

        listView.setOnItemClickListener { _, _, position, _ ->
            showDetailDialog(places[position])
        }
    }

    /**
     * Muestra favoritos disponibles en caché antes de consultar Firestore.
     */
    private fun loadCachedPlaces() {
        val uid = auth.currentUser?.uid

        if (!AppSessionCache.hasDataForUser(uid)) {
            return
        }

        if (AppSessionCache.savedPlaces.isNotEmpty()) {
            renderPlaces(AppSessionCache.savedPlaces)
        }
    }

    /**
     * Solicita la lista actualizada de lugares favoritos.
     */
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

    /**
     * Pinta la lista de lugares favoritos en pantalla.
     */
    private fun renderPlaces(newPlaces: List<SavedPlace>) {
        places = newPlaces.toMutableList()

        if (places.isEmpty()) {
            tvEmpty.visibility = View.VISIBLE
            listView.visibility = View.GONE
        } else {
            tvEmpty.visibility = View.GONE
            listView.visibility = View.VISIBLE

            listView.adapter = object : ArrayAdapter<SavedPlace>(
                requireContext(),
                0,
                places
            ) {

                /**
                 * Crea o reutiliza la fila visual de una lista de la pantalla.
                 */
                override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
                    val itemView = convertView ?: layoutInflater.inflate(
                        R.layout.item_favorite_place,
                        parent,
                        false
                    )

                    val tvName = itemView.findViewById<TextView>(R.id.tvFavoriteName)
                    val tvSubtitle = itemView.findViewById<TextView>(R.id.tvFavoriteSubtitle)

                    val place = getItem(position)

                    if (place != null) {
                        tvName.text = place.nombre
                        tvSubtitle.text = "Toca para ver detalles"
                    }

                    return itemView
                }
            }
        }
    }

    /**
     * Muestra los detalles del lugar favorito seleccionado.
     */
    private fun showDetailDialog(place: SavedPlace) {
        val dialogView = layoutInflater.inflate(R.layout.dialog_favorite_place_details, null)

        val tvTitle = dialogView.findViewById<TextView>(R.id.tvFavoriteDialogTitle)
        val tvClose = dialogView.findViewById<TextView>(R.id.tvCloseFavoriteDialog)
        val tvType = dialogView.findViewById<TextView>(R.id.tvFavoriteDialogType)
        val tvAddress = dialogView.findViewById<TextView>(R.id.tvFavoriteDialogAddress)
        val tvCoordinates = dialogView.findViewById<TextView>(R.id.tvFavoriteDialogCoordinates)
        val btnUseAsDestination =
            dialogView.findViewById<MaterialButton>(R.id.btnUseFavoriteAsDestination)
        val btnUseAsOrigin =
            dialogView.findViewById<MaterialButton>(R.id.btnUseFavoriteAsOrigin)
        val btnEdit = dialogView.findViewById<MaterialButton>(R.id.btnEditFavorite)
        val btnDelete = dialogView.findViewById<MaterialButton>(R.id.btnDeleteFavorite)
        val btnClose = dialogView.findViewById<MaterialButton>(R.id.btnCloseFavoriteDetails)

        tvTitle.text = place.nombre
        tvType.text = getString(R.string.place_detail)
        tvAddress.text = "${getString(R.string.place_name)}: ${place.nombre}"
        tvCoordinates.text = "Lat: ${place.latitud}\nLng: ${place.longitud}"

        val dialog = AlertDialog.Builder(requireContext())
            .setView(dialogView)
            .create()

        tvClose.setOnClickListener {
            dialog.dismiss()
        }

        btnClose.setOnClickListener {
            dialog.dismiss()
        }

        btnUseAsDestination.setOnClickListener {
            dialog.dismiss()
            openInMap(place)
        }

        btnUseAsOrigin.setOnClickListener {
            dialog.dismiss()
            openInMapAsOrigin(place)
        }

        btnEdit.setOnClickListener {
            dialog.dismiss()
            showEditDialog(place)
        }

        btnDelete.setOnClickListener {
            dialog.dismiss()
            showDeleteDialog(place)
        }

        dialog.setOnShowListener {
            dialog.window?.setBackgroundDrawable(ColorDrawable(android.graphics.Color.TRANSPARENT))
        }

        dialog.show()
    }

    /**
     * Abre el mapa usando el lugar favorito como destino.
     */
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

    /**
     * Abre el mapa usando el lugar favorito como origen manual.
     */
    private fun openInMapAsOrigin(place: SavedPlace) {
        val fragment = MapFragment.newInstanceWithOrigin(
            lat = place.latitud,
            lng = place.longitud,
            name = place.nombre
        )

        (activity as? MainActivity)?.supportFragmentManager
            ?.beginTransaction()
            ?.replace(R.id.mainFragmentContainer, fragment)
            ?.addToBackStack(null)
            ?.commit()
    }

    /**
     * Muestra opciones para editar un lugar favorito.
     */
    private fun showEditDialog(place: SavedPlace) {
        val dialogView = layoutInflater.inflate(R.layout.dialog_edit_favorite_place, null)

        val tvClose = dialogView.findViewById<TextView>(R.id.tvCloseEditFavoriteDialog)
        val etName = dialogView.findViewById<EditText>(R.id.etEditFavoriteName)
        val btnConfirm = dialogView.findViewById<MaterialButton>(R.id.btnConfirmEditFavorite)
        val btnCancel = dialogView.findViewById<MaterialButton>(R.id.btnCancelEditFavorite)

        etName.setText(place.nombre)
        etName.setSelection(etName.text?.length ?: 0)

        val dialog = AlertDialog.Builder(requireContext())
            .setView(dialogView)
            .create()

        tvClose.setOnClickListener {
            dialog.dismiss()
        }

        btnCancel.setOnClickListener {
            dialog.dismiss()
        }

        btnConfirm.setOnClickListener {
            val newName = etName.text.toString().trim()

            if (newName.isBlank()) {
                Toast.makeText(
                    requireContext(),
                    getString(R.string.saved_place_empty_name),
                    Toast.LENGTH_SHORT
                ).show()
                return@setOnClickListener
            }

            val updated = place.copy(nombre = newName)

            repo.updatePlace(
                updated,
                onSuccess = {
                    Toast.makeText(requireContext(), "Actualizado", Toast.LENGTH_SHORT).show()
                    dialog.dismiss()
                    loadPlaces()
                },
                onError = {
                    Toast.makeText(requireContext(), it, Toast.LENGTH_SHORT).show()
                }
            )
        }

        dialog.setOnShowListener {
            dialog.window?.setBackgroundDrawable(ColorDrawable(android.graphics.Color.TRANSPARENT))
        }

        dialog.show()
    }

    /**
     * Muestra confirmación antes de eliminar un lugar favorito.
     */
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
