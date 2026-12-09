package com.example.safevision.ui

import android.os.Bundle
import android.view.View
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.lifecycle.ViewModelProvider
import androidx.navigation.fragment.findNavController
import com.example.safevision.R
import com.example.safevision.databinding.FragmentRegisterBinding

class RegisterFragment : Fragment(R.layout.fragment_register) {
    private var _binding: FragmentRegisterBinding? = null
    private val binding get() = requireNotNull(_binding)
    private lateinit var viewModel: AppViewModel

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        _binding = FragmentRegisterBinding.bind(view)
        viewModel = ViewModelProvider(requireActivity())[AppViewModel::class.java]
        SafeVisionImages.load(requireContext(), binding.logoImage, "ic_safevision_shield.svg")

        binding.registerButton.setOnClickListener {
            val registered = viewModel.register(
                name = binding.nameInput.text?.toString().orEmpty(),
                email = binding.emailInput.text?.toString().orEmpty(),
                password = binding.passwordInput.text?.toString().orEmpty(),
                confirmation = binding.confirmPasswordInput.text?.toString().orEmpty()
            )
            if (registered) {
                Toast.makeText(
                    requireContext(),
                    getString(R.string.registration_success),
                    Toast.LENGTH_SHORT
                ).show()
                findNavController().navigate(R.id.action_register_to_login)
            } else {
                binding.registerError.visibility = View.VISIBLE
            }
        }
        binding.returnToLoginButton.setOnClickListener {
            findNavController().navigate(R.id.action_register_to_login)
        }
    }

    override fun onDestroyView() {
        _binding = null
        super.onDestroyView()
    }
}
