package com.example.electroroutecyl.ui.routes

import android.app.AlertDialog
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import com.example.electroroutecyl.MainActivity
import com.example.electroroutecyl.R
import com.example.electroroutecyl.data.model.RouteInfo
import com.example.electroroutecyl.databinding.FragmentRoutesBinding
import com.example.electroroutecyl.viewmodel.RoutesViewModel
import com.google.android.material.button.MaterialButton
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Pantalla que muestra y gestiona el historial de rutas guardadas.
 */
class RoutesFragment : Fragment() {

    private var _binding: FragmentRoutesBinding? = null
    private val binding get() = _binding!!

    private val viewModel: RoutesViewModel by viewModels()

    /**
     * Infla el binding de la pantalla y devuelve su vista raíz.
     */
    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentRoutesBinding.inflate(inflater, container, false)
        return binding.root
    }

    /**
     * Configura listeners, observadores y datos iniciales de la vista.
     */
    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        observe()
    }

    /**
     * Refresca el historial al volver desde otra pantalla o tras un guardado reciente.
     */
    override fun onResume() {
        super.onResume()
        viewModel.loadRoutes()
    }

    /**
     * Observa el historial de rutas y refresca la lista mostrada.
     */
    private fun observe() {
        viewModel.routes.observe(viewLifecycleOwner) { routes ->
            renderRoutes(routes)
        }

        viewModel.message.observe(viewLifecycleOwner) {
            Toast.makeText(requireContext(), it, Toast.LENGTH_SHORT).show()
        }
    }

    /**
     * Pinta el historial de rutas o el estado vacío correspondiente.
     */
    private fun renderRoutes(routes: List<RouteInfo>) {
        binding.containerRoutes.removeAllViews()

        if (routes.isEmpty()) {
            binding.tvEmpty.visibility = View.VISIBLE
            binding.tvEmpty.text = getString(R.string.routes_empty)
            return
        }

        binding.tvEmpty.visibility = View.GONE

        routes.forEach { route ->
            val view = layoutInflater.inflate(R.layout.item_route, binding.containerRoutes, false)

            val tv = view.findViewById<TextView>(R.id.tvRouteItem)
            tv.text = getRouteHistoryTitle(route)

            view.setOnClickListener {
                showOptions(route)
            }

            binding.containerRoutes.addView(view)
        }
    }

    /**
     * Muestra acciones disponibles para una ruta guardada.
     */
    private fun showOptions(route: RouteInfo) {
        val dialogView = layoutInflater.inflate(R.layout.dialog_saved_route_options, null)

        val tvTitle = dialogView.findViewById<TextView>(R.id.tvSavedRouteOptionsTitle)
        val tvClose = dialogView.findViewById<TextView>(R.id.tvCloseSavedRouteOptions)
        val btnDetail = dialogView.findViewById<MaterialButton>(R.id.btnSavedRouteDetail)
        val btnUse = dialogView.findViewById<MaterialButton>(R.id.btnSavedRouteUse)
        val btnDelete = dialogView.findViewById<MaterialButton>(R.id.btnSavedRouteDelete)
        val btnCancel = dialogView.findViewById<MaterialButton>(R.id.btnSavedRouteCancel)

        tvTitle.text = getRouteHistoryTitle(route)

        val dialog = AlertDialog.Builder(requireContext())
            .setView(dialogView)
            .create()

        tvClose.setOnClickListener {
            dialog.dismiss()
        }

        btnCancel.setOnClickListener {
            dialog.dismiss()
        }

        btnDetail.setOnClickListener {
            dialog.dismiss()
            showDetail(route)
        }

        btnUse.setOnClickListener {
            dialog.dismiss()
            goToMap(route)
        }

        btnDelete.setOnClickListener {
            dialog.dismiss()
            confirmDelete(route)
        }

        dialog.setOnShowListener {
            dialog.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        }

        dialog.show()
    }

    /**
     * Muestra el detalle completo de una ruta del historial.
     */
    private fun showDetail(route: RouteInfo) {
        val dialogView = layoutInflater.inflate(R.layout.dialog_saved_route_detail, null)

        val tvTitle = dialogView.findViewById<TextView>(R.id.tvSavedRouteDetailTitle)
        val tvClose = dialogView.findViewById<TextView>(R.id.tvCloseSavedRouteDetail)
        val tvMessage = dialogView.findViewById<TextView>(R.id.tvSavedRouteDetailMessage)
        val btnClose = dialogView.findViewById<MaterialButton>(R.id.btnCloseSavedRouteDetail)

        tvTitle.text = getRouteHistoryTitle(route)
        tvMessage.text = buildRouteDetailMessage(route)

        val dialog = AlertDialog.Builder(requireContext())
            .setView(dialogView)
            .create()

        tvClose.setOnClickListener {
            dialog.dismiss()
        }

        btnClose.setOnClickListener {
            dialog.dismiss()
        }

        dialog.setOnShowListener {
            dialog.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        }

        dialog.show()
    }

    /**
     * Construye el texto con datos técnicos de una ruta guardada.
     */
    private fun buildRouteDetailMessage(route: RouteInfo): String {
        val origin = getDisplayRouteName(
            name = route.origenNombre,
            fallback = getString(R.string.route_origin_unknown)
        )

        val destination = getDisplayRouteName(
            name = route.destinoNombre,
            fallback = getString(R.string.route_destination_unknown)
        )

        val vehicleName = route.vehicleName
            ?: listOfNotNull(route.vehicleBrand, route.vehicleModel)
                .joinToString(" ")
                .ifBlank { getString(R.string.route_unknown_short) }

        val initialBattery = route.initialBatteryPercent?.let {
            "$it%"
        } ?: getString(R.string.route_unknown_short)

        val arrivalBattery = route.estimatedArrivalBatteryPercent?.let {
            "$it%"
        } ?: getString(R.string.route_unknown_short)

        val reserveBattery = route.reserveBatteryPercent?.let {
            "$it%"
        } ?: getString(R.string.route_unknown_short)

        val adjustedConsumption = route.adjustedConsumptionKwh100km?.let {
            String.format(Locale.getDefault(), "%.1f kWh/100 km", it)
        } ?: getString(R.string.route_unknown_short)

        val estimatedRange = route.estimatedRangeKm?.let {
            String.format(Locale.getDefault(), "%.1f km", it)
        } ?: getString(R.string.route_unknown_short)

        val estimatedRouteConsumption = route.estimatedRouteConsumptionKwh?.let {
            String.format(Locale.getDefault(), "%.1f kWh", it)
        } ?: getString(R.string.route_unknown_short)

        val originTemperature = route.originTemperature?.let {
            String.format(Locale.getDefault(), "%.1f °C", it)
        } ?: getString(R.string.route_unknown_short)

        val destinationTemperature = route.destinationTemperature?.let {
            String.format(Locale.getDefault(), "%.1f °C", it)
        } ?: getString(R.string.route_unknown_short)

        val averageTemperature = route.averageTemperature?.let {
            String.format(Locale.getDefault(), "%.1f °C", it)
        } ?: getString(R.string.route_unknown_short)

        val routeType = formatRouteType(route.routeType)
        val routeResult = formatRouteResult(route.routeResultMode)

        val chargingStationName = route.chargingStationName
            ?: getString(R.string.route_unknown_short)

        val batteryAtStation = route.batteryAtStationPercent?.let {
            "$it%"
        } ?: getString(R.string.route_unknown_short)

        val targetBatteryAfterCharge = route.targetBatteryAfterChargePercent?.let {
            "$it%"
        } ?: getString(R.string.route_unknown_short)

        val chargingMinutes = route.estimatedChargingMinutes?.let {
            formatDuration(it)
        } ?: getString(R.string.route_unknown_short)

        val totalDurationWithCharging = route.totalDurationWithChargingMin?.let {
            formatDuration(it)
        } ?: getString(R.string.route_unknown_short)

        return """
Origen: $origin
Destino: $destination

Distancia: ${String.format(Locale.getDefault(), "%.1f km", route.distanciaKm)}
Duración: ${formatDuration(route.duracionMin)}

Vehículo: $vehicleName
Batería inicial: $initialBattery
Batería estimada al llegar: $arrivalBattery
Margen de seguridad: $reserveBattery

Consumo ajustado: $adjustedConsumption
Autonomía estimada: $estimatedRange
Consumo estimado de la ruta: $estimatedRouteConsumption

Temperatura origen: $originTemperature
Temperatura destino: $destinationTemperature
Temperatura media: $averageTemperature

Tipo de ruta: $routeType
Resultado: $routeResult

Estación de carga: $chargingStationName
Batería al llegar a estación: $batteryAtStation
Batería objetivo tras carga: $targetBatteryAfterCharge
Tiempo estimado de carga: $chargingMinutes
Duración total con carga: $totalDurationWithCharging
        """.trimIndent()
    }

    /**
     * Abre el mapa con origen y destino de la ruta guardada.
     */
    private fun goToMap(route: RouteInfo) {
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

        val dialogView = layoutInflater.inflate(R.layout.dialog_route_use, null)

        val tvClose = dialogView.findViewById<TextView>(R.id.tvCloseRouteUse)
        val btnConfirm = dialogView.findViewById<MaterialButton>(R.id.btnConfirmRouteUse)
        val btnCancel = dialogView.findViewById<MaterialButton>(R.id.btnCancelRouteUse)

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
     * Solicita confirmación antes de eliminar el elemento seleccionado.
     */
    private fun confirmDelete(route: RouteInfo) {
        AlertDialog.Builder(requireContext())
            .setTitle(getString(R.string.route_delete_title))
            .setMessage(getString(R.string.route_delete_message))
            .setPositiveButton(getString(R.string.routes_option_delete)) { _, _ ->
                viewModel.deleteRoute(route.id)
            }
            .setNegativeButton(getString(R.string.action_cancel), null)
            .show()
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
     * Convierte minutos de ruta en texto de horas y minutos.
     */
    private fun formatDuration(minutes: Int): String {
        if (minutes < 60) {
            return getString(R.string.route_duration_minutes_short, minutes)
        }

        val hours = minutes / 60
        val remainingMinutes = minutes % 60

        return getString(
            R.string.route_duration_hours_minutes_short,
            hours,
            remainingMinutes
        )
    }

    /**
     * Traduce el tipo de conducción guardado a texto de interfaz.
     */
    private fun formatRouteType(routeType: String?): String {
        return when (routeType) {
            "CITY" -> getString(R.string.route_type_city)
            "MIXED" -> getString(R.string.route_type_mixed)
            "HIGHWAY" -> getString(R.string.route_type_highway)
            else -> getString(R.string.route_unknown_short)
        }
    }

    /**
     * Traduce el resultado de planificación a texto de interfaz.
     */
    private fun formatRouteResult(routeResultMode: String?): String {
        return when (routeResultMode) {
            "DIRECT" -> getString(R.string.route_result_direct)
            "DIRECT_LOW_BATTERY" -> getString(R.string.route_result_direct_low_battery)
            "VIA_CHARGING_STATION" -> getString(R.string.route_result_via_charging_station)
            "TO_CHARGING_STATION" -> getString(R.string.route_result_to_charging_station)
            else -> getString(R.string.route_unknown_short)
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
