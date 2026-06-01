package com.example.electroroutecyl.viewmodel

import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import com.example.electroroutecyl.data.model.SavedPlace
import com.example.electroroutecyl.data.repository.FavoritesRepository

/**
 * Gestiona el estado de los lugares favoritos del usuario.
 */
class FavoritesViewModel : ViewModel() {

    private val repository = FavoritesRepository()

    private val _savedPlaces = MutableLiveData<List<SavedPlace>>()
    val savedPlaces: LiveData<List<SavedPlace>> = _savedPlaces

    private val _message = MutableLiveData<String>()
    val message: LiveData<String> = _message

    /**
     * Solicita la lista actualizada de lugares favoritos.
     */
    fun loadPlaces() {
        repository.getSavedPlaces(
            onSuccess = {
                _savedPlaces.value = it.sortedBy { place -> place.nombre.lowercase() }
            },
            onError = {
                _message.value = it
            }
        )
    }

    /**
     * Añade un favorito y actualiza el estado mostrado en la pantalla.
     */
    fun addPlace(place: SavedPlace) {
        repository.addPlace(
            place = place,
            onSuccess = {
                _message.value = "Lugar guardado correctamente."
                loadPlaces()
            },
            onError = {
                _message.value = it
            }
        )
    }

    /**
     * Guarda cambios de un favorito y refresca la lista observada.
     */
    fun updatePlace(place: SavedPlace) {
        repository.updatePlace(
            place = place,
            onSuccess = {
                _message.value = "Lugar actualizado correctamente."
                loadPlaces()
            },
            onError = {
                _message.value = it
            }
        )
    }

    /**
     * Elimina un favorito y actualiza la lista de lugares guardados.
     */
    fun deletePlace(placeId: String) {
        repository.deletePlace(
            placeId = placeId,
            onSuccess = {
                _message.value = "Lugar eliminado correctamente."
                loadPlaces()
            },
            onError = {
                _message.value = it
            }
        )
    }
}
