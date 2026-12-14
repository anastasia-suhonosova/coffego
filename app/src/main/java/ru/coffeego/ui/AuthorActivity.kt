package ru.coffeego.ui

import android.app.Activity
import android.os.Bundle
import ru.coffeego.databinding.ActivityAuthorBinding

class AuthorActivity : CoffeeActivity() {
    private var _binding: ActivityAuthorBinding? = null
    private val binding get() = requireNotNull(_binding)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        _binding = ActivityAuthorBinding.inflate(layoutInflater)
        setContentView(binding.root)
        binding.back.setOnClickListener { finish() }
    }
    override fun onDestroy() { _binding = null; super.onDestroy() }
}
