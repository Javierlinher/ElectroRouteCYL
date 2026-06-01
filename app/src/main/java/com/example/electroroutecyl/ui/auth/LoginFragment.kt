package com.example.electroroutecyl.ui.auth

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.util.Patterns
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import com.example.electroroutecyl.AuthActivity
import com.example.electroroutecyl.MainActivity
import com.example.electroroutecyl.R
import com.example.electroroutecyl.databinding.FragmentLoginBinding
import com.example.electroroutecyl.viewmodel.AuthState
import com.example.electroroutecyl.viewmodel.AuthViewModel
import com.google.android.gms.auth.api.signin.GoogleSignIn
import com.google.android.gms.auth.api.signin.GoogleSignInClient
import com.google.android.gms.auth.api.signin.GoogleSignInOptions
import com.google.android.gms.common.api.ApiException

/**
 * Pantalla de acceso con email, contraseña y autenticación con Google.
 */
class LoginFragment : Fragment() {

    private var _binding: FragmentLoginBinding? = null
    private val binding get() = _binding!!

    private val authViewModel: AuthViewModel by activityViewModels()

    private lateinit var googleSignInClient: GoogleSignInClient

    private val launcher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val task = GoogleSignIn.getSignedInAccountFromIntent(result.data)

            try {
                val account = task.getResult(ApiException::class.java)
                val idToken = account.idToken

                if (idToken != null) {
                    authViewModel.loginWithGoogle(idToken)
                } else {
                    Toast.makeText(
                        requireContext(),
                        getString(R.string.error_google_login),
                        Toast.LENGTH_SHORT
                    ).show()
                }
            } catch (e: Exception) {
                Toast.makeText(
                    requireContext(),
                    getString(R.string.error_google_login),
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
    }

    /**
     * Infla el binding de la pantalla y devuelve su vista raíz.
     */
    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentLoginBinding.inflate(inflater, container, false)
        return binding.root
    }

    /**
     * Configura listeners, observadores y datos iniciales de la vista.
     */
    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        setupGoogle()
        setupListeners()
        observeAuthState()
    }

    /**
     * Configura el inicio de sesión con Google en la pantalla de acceso.
     */
    private fun setupGoogle() {
        val options = GoogleSignInOptions.Builder(GoogleSignInOptions.DEFAULT_SIGN_IN)
            .requestIdToken(getString(R.string.default_web_client_id))
            .requestEmail()
            .build()

        googleSignInClient = GoogleSignIn.getClient(requireActivity(), options)
    }

    /**
     * Configura los listeners de botones y acciones principales.
     */
    private fun setupListeners() {
        binding.btnLogin.setOnClickListener {
            val email = binding.etEmail.text.toString().trim()
            val password = binding.etPassword.text.toString().trim()

            if (validateInputs(email, password)) {
                authViewModel.login(email, password)
            }
        }

        binding.btnGoogle.setOnClickListener {
            launcher.launch(googleSignInClient.signInIntent)
        }

        binding.tvForgotPassword.setOnClickListener {
            val email = binding.etEmail.text.toString().trim()

            if (email.isBlank()) {
                binding.tilEmail.error = getString(R.string.error_empty_email)
                return@setOnClickListener
            }

            if (!Patterns.EMAIL_ADDRESS.matcher(email).matches()) {
                binding.tilEmail.error = getString(R.string.error_invalid_email)
                return@setOnClickListener
            }

            binding.tilEmail.error = null
            authViewModel.resetPassword(email)
        }

        binding.tvGoToRegister.setOnClickListener {
            (activity as? AuthActivity)?.showRegister()
        }
    }

    /**
     * Valida email y contraseña antes de intentar iniciar sesión.
     */
    private fun validateInputs(email: String, password: String): Boolean {
        var isValid = true

        binding.tilEmail.error = null
        binding.tilPassword.error = null

        if (email.isBlank()) {
            binding.tilEmail.error = getString(R.string.error_empty_email)
            isValid = false
        } else if (!Patterns.EMAIL_ADDRESS.matcher(email).matches()) {
            binding.tilEmail.error = getString(R.string.error_invalid_email)
            isValid = false
        }

        if (password.isBlank()) {
            binding.tilPassword.error = getString(R.string.error_empty_password)
            isValid = false
        } else if (password.length < 6) {
            binding.tilPassword.error = getString(R.string.error_short_password)
            isValid = false
        }

        return isValid
    }

    /**
     * Observa el estado de autenticación y actualiza navegación y errores.
     */
    private fun observeAuthState() {
        authViewModel.authState.observe(viewLifecycleOwner) { state ->
            when (state) {
                is AuthState.Loading -> {
                    setLoading(true)
                }

                is AuthState.Authenticated -> {
                    setLoading(false)
                    startActivity(Intent(requireContext(), MainActivity::class.java))
                    requireActivity().finish()
                }

                is AuthState.Error -> {
                    setLoading(false)
                    Toast.makeText(
                        requireContext(),
                        mapFirebaseError(state.message),
                        Toast.LENGTH_SHORT
                    ).show()
                }

                is AuthState.Unauthenticated -> {
                    setLoading(false)
                }
            }
        }

        authViewModel.resetPasswordMessage.observe(viewLifecycleOwner) { message ->
            Toast.makeText(requireContext(), message, Toast.LENGTH_SHORT).show()
        }
    }

    /**
     * Activa o desactiva el estado de carga del formulario de acceso.
     */
    private fun setLoading(isLoading: Boolean) {
        binding.progressBar.visibility = if (isLoading) View.VISIBLE else View.GONE
        binding.btnLogin.isEnabled = !isLoading
        binding.btnGoogle.isEnabled = !isLoading
        binding.tvGoToRegister.isEnabled = !isLoading
        binding.tvForgotPassword.isEnabled = !isLoading
    }

    /**
     * Traduce errores de Firebase a mensajes comprensibles para el usuario.
     */
    private fun mapFirebaseError(message: String?): String {
        return when {
            message?.contains("badly formatted", true) == true ->
                getString(R.string.error_invalid_email)

            message?.contains("password is invalid", true) == true ->
                getString(R.string.error_wrong_password)

            message?.contains("INVALID_LOGIN_CREDENTIALS", true) == true ->
                getString(R.string.error_invalid_credentials)

            message?.contains("no user record", true) == true ->
                getString(R.string.error_user_not_found)

            else ->
                getString(R.string.error_generic)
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
