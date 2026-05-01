package com.example.electroroutecyl.ui.routes

import android.app.AlertDialog
import android.os.Bundle
import android.view.*
import android.widget.TextView
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import com.example.electroroutecyl.R
import com.example.electroroutecyl.databinding.FragmentRoutesBinding
import com.example.electroroutecyl.viewmodel.RoutesViewModel

class RoutesFragment : Fragment() {

    private var _binding: FragmentRoutesBinding? = null
    private val binding get() = _binding!!

    private val viewModel: RoutesViewModel by viewModels()

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentRoutesBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        observe()
        viewModel.loadRoutes()
    }

    private fun observe() {
        viewModel.routes.observe(viewLifecycleOwner) { routes ->
            renderRoutes(routes)
        }

        viewModel.message.observe(viewLifecycleOwner) {
            Toast.makeText(requireContext(), it, Toast.LENGTH_SHORT).show()
        }
    }

    private fun renderRoutes(routes: List<com.example.electroroutecyl.data.model.RouteInfo>) {
        binding.containerRoutes.removeAllViews()

        if (routes.isEmpty()) {
            binding.tvEmpty.visibility = View.VISIBLE
            binding.tvEmpty.text = getString(R.string.routes_empty)
            return
        }

        binding.tvEmpty.visibility = View.GONE

        routes.forEach { route ->
            val view = layoutInflater.inflate(R.layout.item_route, null)

            val tv = view.findViewById<TextView>(R.id.tvRouteItem)

            tv.text = getString(
                R.string.home_route_item_format,
                route.origenNombre,
                route.destinoNombre,
                route.distanciaKm,
                route.duracionMin
            )

            view.setOnClickListener {
                showOptions(route)
            }

            binding.containerRoutes.addView(view)
        }
    }

    private fun showOptions(route: com.example.electroroutecyl.data.model.RouteInfo) {
        AlertDialog.Builder(requireContext())
            .setTitle(getString(R.string.routes_title))
            .setItems(arrayOf(
                getString(R.string.routes_option_detail),
                getString(R.string.routes_option_use),
                getString(R.string.routes_option_delete)
            )) { _, which ->
                when (which) {
                    0 -> showDetail(route)
                    1 -> goToMap(route)
                    2 -> confirmDelete(route)
                }
            }
            .show()
    }

    private fun showDetail(route: com.example.electroroutecyl.data.model.RouteInfo) {
        val message = getString(
            R.string.route_detail_format,
            route.origenNombre,
            route.destinoNombre,
            route.distanciaKm,
            route.duracionMin
        )

        AlertDialog.Builder(requireContext())
            .setTitle(getString(R.string.route_detail_title))
            .setMessage(message)
            .setPositiveButton(getString(R.string.action_ok), null)
            .show()
    }

    private fun goToMap(route: com.example.electroroutecyl.data.model.RouteInfo) {
        AlertDialog.Builder(requireContext())
            .setTitle(getString(R.string.route_use_title))
            .setMessage(getString(R.string.route_use_message))
            .setPositiveButton(getString(R.string.action_yes)) { _, _ ->
                val fragment = com.example.electroroutecyl.ui.map.MapFragment.newInstance(
                    route.destinoLatitud,
                    route.destinoLongitud,
                    route.destinoNombre
                )

                requireActivity().supportFragmentManager.beginTransaction()
                    .replace(R.id.mainFragmentContainer, fragment)
                    .addToBackStack(null)
                    .commit()
            }
            .setNegativeButton(getString(R.string.action_cancel), null)
            .show()
    }

    private fun confirmDelete(route: com.example.electroroutecyl.data.model.RouteInfo) {
        AlertDialog.Builder(requireContext())
            .setTitle(getString(R.string.route_delete_title))
            .setMessage(getString(R.string.route_delete_message))
            .setPositiveButton(getString(R.string.routes_option_delete)) { _, _ ->
                viewModel.deleteRoute(route.id)
            }
            .setNegativeButton(getString(R.string.action_cancel), null)
            .show()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}