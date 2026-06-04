package com.example.electroroutecyl.ui.home

import android.app.AlertDialog
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import com.example.electroroutecyl.MainActivity
import com.example.electroroutecyl.R
import com.example.electroroutecyl.data.model.RouteInfo
import com.example.electroroutecyl.databinding.FragmentHomeBinding
import com.example.electroroutecyl.viewmodel.HomeViewModel
import com.google.android.material.bottomnavigation.BottomNavigationView
import com.google.android.material.button.MaterialButton
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Pantalla inicial con resumen de usuario, vehículo y rutas recientes.
 */
class HomeFragment : Fragment() {

    private var _binding: FragmentHomeBinding? = null
    private val binding get() = _binding!!

    private val viewModel: HomeViewModel by viewModels()

    /**
     * Infla el binding de la pantalla y devuelve su vista raíz.
     */
    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentHomeBinding.inflate(inflater, container, false)
        return binding.root
    }

    /**
     * Configura listeners, observadores y datos iniciales de la vista.
     */
    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        setupListeners()
        observeViewModel()
        viewModel.loadHomeData()
    }

    /**
     * Configura los listeners de botones y acciones principales.
     */
    private fun setupListeners() {
        binding.btnGoToMap.setOnClickListener {
            (activity as? MainActivity)
                ?.findViewById<BottomNavigationView>(R.id.bottomNavigation)
                ?.selectedItemId = R.id.menu_map
        }

        binding.btnAllRoutes.setOnClickListener {
            (activity as? MainActivity)?.openRoutesList()
        }
    }

    /**
     * Observa los LiveData del ViewModel y actualiza la pantalla.
     */
    private fun observeViewModel() {
        viewModel.userName.observe(viewLifecycleOwner) { userName ->
            binding.tvGreeting.text = getString(R.string.home_greeting_format, userName)
        }

        viewModel.currentVehicle.observe(viewLifecycleOwner) { vehicle ->
            if (vehicle == null) {
                binding.layoutVehicleInfo.visibility = View.GONE
                binding.tvNoVehicle.visibility = View.VISIBLE
            } else {
                binding.layoutVehicleInfo.visibility = View.VISIBLE
                binding.tvNoVehicle.visibility = View.GONE

                binding.tvVehicleName.text = vehicle.nombreVisible
                binding.tvVehicleBrandModel.text = getString(
                    R.string.vehicle_brand_model_format,
                    vehicle.marca,
                    vehicle.modelo
                )
                binding.tvBatteryValue.text = getString(
                    R.string.vehicle_battery_value_format,
                    vehicle.bateriaMaximaKwh
                )
                binding.tvConsumptionValue.text = getString(
                    R.string.vehicle_consumption_value_format,
                    vehicle.consumoMedioKwh100km
                )
            }
        }

        viewModel.estimatedRangeText.observe(viewLifecycleOwner) { rangeText ->
            binding.tvRangeValue.text = rangeText
        }

        viewModel.recentRoutes.observe(viewLifecycleOwner) { routes ->
            renderRecentRoutes(routes)
        }

        viewModel.message.observe(viewLifecycleOwner) { message ->
            Toast.makeText(requireContext(), message, Toast.LENGTH_SHORT).show()
        }
    }

    /**
     * Muestra en inicio las rutas recientes del usuario.
     */
    private fun renderRecentRoutes(routes: List<RouteInfo>) {
        binding.layoutRecentRoutesList.removeAllViews()

        if (routes.isEmpty()) {
            binding.tvRecentRoutesPlaceholder.visibility = View.VISIBLE
            binding.layoutRecentRoutesList.visibility = View.GONE
            return
        }

        binding.tvRecentRoutesPlaceholder.visibility = View.GONE
        binding.layoutRecentRoutesList.visibility = View.VISIBLE

        routes.forEach { route ->
            val routeView = TextView(requireContext()).apply {
                text = getRouteHistoryTitle(route)
                textSize = 16f
                setPadding(0, 12, 0, 12)
                isClickable = true
                isFocusable = true

                setOnClickListener {
                    showSavedRouteDialog(route)
                }
            }

            binding.layoutRecentRoutesList.addView(
                routeView,
                LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                )
            )
        }
    }

    /**
     * Muestra el detalle de una ruta reciente guardada.
     */
    private fun showSavedRouteDialog(route: RouteInfo) {
        if (route.destinoLatitud == 0.0 && route.destinoLongitud == 0.0) {
            Toast.makeText(
                requireContext(),
                getString(R.string.saved_route_invalid_destination),
                Toast.LENGTH_SHORT
            ).show()
            return
        }

        val destination = getDisplayRouteName(
            name = route.destinoNombre,
            fallback = getString(R.string.route_destination_unknown)
        )

        val dialogView = layoutInflater.inflate(R.layout.dialog_home_saved_route, null)

        val tvTitle = dialogView.findViewById<TextView>(R.id.tvHomeSavedRouteTitle)
        val tvClose = dialogView.findViewById<TextView>(R.id.tvCloseHomeSavedRouteDialog)
        val tvMessage = dialogView.findViewById<TextView>(R.id.tvHomeSavedRouteMessage)
        val btnGo = dialogView.findViewById<MaterialButton>(R.id.btnGoHomeSavedRouteDialog)
        val btnCancel =
            dialogView.findViewById<MaterialButton>(R.id.btnCancelHomeSavedRouteDialog)

        tvTitle.text = getRouteHistoryTitle(route)
        tvMessage.text = getString(
            R.string.saved_route_dialog_message,
            destination
        )

        val dialog = AlertDialog.Builder(requireContext())
            .setView(dialogView)
            .create()

        tvClose.setOnClickListener {
            dialog.dismiss()
        }

        btnCancel.setOnClickListener {
            dialog.dismiss()
        }

        btnGo.setOnClickListener {
            dialog.dismiss()
            (activity as? MainActivity)?.openMapWithDestination(
                lat = route.destinoLatitud,
                lng = route.destinoLongitud,
                name = destination
            )
        }

        dialog.setOnShowListener {
            dialog.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        }

        dialog.show()
    }

    /**
     * Genera el título mostrado para una ruta del historial.
     */
    private fun getRouteHistoryTitle(route: RouteInfo): String {
        return getString(
            R.string.route_history_title_format,
            formatRouteDate(route.fechaGuardado)
        )
    }

    /**
     * Devuelve un nombre legible para origen o destino de ruta.
     */
    private fun getDisplayRouteName(name: String?, fallback: String): String {
        val cleanName = name.orEmpty().trim()

        if (cleanName.isBlank()) {
            return fallback
        }

        val lowerName = cleanName.lowercase(Locale.getDefault())

        return when (lowerName) {
            "origen", "origin" -> getString(R.string.route_origin_unknown)
            "destino", "destination" -> getString(R.string.route_destination_unknown)
            else -> cleanName
        }
    }

    /**
     * Formatea la fecha de una ruta guardada para mostrarla.
     */
    private fun formatRouteDate(timestamp: Long): String {
        return SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault())
            .format(Date(timestamp))
    }

    /**
     * Refresca datos o sensores al volver a mostrar la pantalla.
     */
    override fun onResume() {
        super.onResume()
        viewModel.loadHomeData()
    }

    /**
     * Refresca los datos al volver a mostrar la pestaña de inicio.
     */
    override fun onHiddenChanged(hidden: Boolean) {
        super.onHiddenChanged(hidden)

        if (!hidden && _binding != null) {
            viewModel.loadHomeData()
        }
    }

    /**
     * Libera el binding para evitar referencias a vistas destruidas.
     */
    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
