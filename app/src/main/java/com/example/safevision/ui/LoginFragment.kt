package com.example.safevision.ui

import android.os.Bundle
import android.view.View
import androidx.fragment.app.Fragment
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.fragment.findNavController
import com.example.safevision.R
import com.example.safevision.databinding.FragmentLoginBinding
import kotlinx.coroutines.launch

class LoginFragment : Fragment(R.layout.fragment_login) {
    private var _binding: FragmentLoginBinding? = null
    private val binding get() = requireNotNull(_binding)
    private lateinit var viewModel: AppViewModel

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        _binding = FragmentLoginBinding.bind(view)
        viewModel = ViewModelProvider(requireActivity())[AppViewModel::class.java]
        binding.loginError.visibility = View.GONE
        SafeVisionImages.load(requireContext(), binding.logoImage, "ic_safevision_shield.svg")

        binding.loginButton.setOnClickListener {
            val email = binding.emailInput.text?.toString().orEmpty()
            val password = binding.passwordInput.text?.toString().orEmpty()
            viewModel.signIn(email, password)
        }
        binding.createAccountButton.setOnClickListener {
            findNavController().navigate(R.id.action_login_to_register)
        }

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.signInState.collect { state ->
                    binding.loginButton.isEnabled = !state.isLoading
                    binding.loginButton.text = getString(
                        if (state.isLoading) R.string.sign_in_progress else R.string.sign_in_button
                    )
                    binding.loginError.text = state.errorMessage.orEmpty()
                    binding.loginError.visibility =
                        if (state.errorMessage == null) View.GONE else View.VISIBLE

                    if (state.isAuthenticated) {
                        val navController = findNavController()
                        if (navController.currentDestination?.id == R.id.loginFragment) {
                            navController.navigate(R.id.action_login_to_dashboard)
                        }
                    }
                }
            }
        }
    }

    override fun onDestroyView() {
        _binding = null
        super.onDestroyView()
    }
}
