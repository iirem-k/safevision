package com.example.safevision.ui

import android.os.Bundle
import android.view.View
import androidx.fragment.app.Fragment
import androidx.lifecycle.ViewModelProvider
import androidx.navigation.fragment.findNavController
import com.example.safevision.R
import com.example.safevision.databinding.FragmentLoginBinding

class LoginFragment : Fragment(R.layout.fragment_login) {
    private var _binding: FragmentLoginBinding? = null
    private val binding get() = requireNotNull(_binding)
    private lateinit var viewModel: AppViewModel

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        _binding = FragmentLoginBinding.bind(view)
        viewModel = ViewModelProvider(requireActivity())[AppViewModel::class.java]
        SafeVisionImages.load(requireContext(), binding.logoImage, "ic_safevision_shield.svg")

        binding.loginButton.setOnClickListener {
            val email = binding.emailInput.text?.toString().orEmpty()
            val password = binding.passwordInput.text?.toString().orEmpty()
            if (viewModel.signIn(email, password)) {
                findNavController().navigate(R.id.action_login_to_dashboard)
            } else {
                binding.loginError.visibility = View.VISIBLE
            }
        }
        binding.createAccountButton.setOnClickListener {
            findNavController().navigate(R.id.action_login_to_register)
        }
    }

    override fun onDestroyView() {
        _binding = null
        super.onDestroyView()
    }
}
