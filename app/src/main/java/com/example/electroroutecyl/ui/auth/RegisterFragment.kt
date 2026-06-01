package com.example.electroroutecyl.ui.auth

import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import com.example.electroroutecyl.AuthActivity
import com.example.electroroutecyl.MainActivity
import com.example.electroroutecyl.databinding.FragmentRegisterBinding
import com.example.electroroutecyl.viewmodel.AuthState
import com.example.electroroutecyl.viewmodel.AuthViewModel

/**
 * Pantalla de creación de cuenta para nuevos usuarios.
 */
class RegisterFragment : Fragment() {

    private var _binding: FragmentRegisterBinding? = null
    private val binding get() = _binding!!

    private val authViewModel: AuthViewModel by activityViewModels()

    /**
     * Infla el binding de la pantalla y devuelve su vista raíz.
     */
    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentRegisterBinding.inflate(inflater, container, false)
        return binding.root
    }

    /**
     * Configura listeners, observadores y datos iniciales de la vista.
     */
    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        setupListeners()
        observeAuthState()
    }

    /**
     * Configura los listeners de botones y acciones principales.
     */
    private fun setupListeners() {
        binding.btnRegister.setOnClickListener {
            val nombreVisible = binding.etNombreVisible.text.toString()
            val email = binding.etEmail.text.toString()
            val password = binding.etPassword.text.toString()

            authViewModel.register(nombreVisible, email, password)
        }

        binding.tvGoToLogin.setOnClickListener {
            (activity as? AuthActivity)?.showLogin()
        }
    }

    /**
     * Observa el estado de autenticación y actualiza navegación y errores.
     */
    private fun observeAuthState() {
        authViewModel.authState.observe(viewLifecycleOwner) { state ->
            when (state) {
                is AuthState.Loading -> {
                    binding.btnRegister.isEnabled = false
                    binding.progressBar.visibility = View.VISIBLE
                }

                is AuthState.Authenticated -> {
                    binding.btnRegister.isEnabled = true
                    binding.progressBar.visibility = View.GONE

                    startActivity(Intent(requireContext(), MainActivity::class.java))
                    requireActivity().finish()
                }

                is AuthState.Error -> {
                    binding.btnRegister.isEnabled = true
                    binding.progressBar.visibility = View.GONE

                    Toast.makeText(requireContext(), state.message, Toast.LENGTH_SHORT).show()
                }

                is AuthState.Unauthenticated -> {
                    binding.btnRegister.isEnabled = true
                    binding.progressBar.visibility = View.GONE
                }
            }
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
