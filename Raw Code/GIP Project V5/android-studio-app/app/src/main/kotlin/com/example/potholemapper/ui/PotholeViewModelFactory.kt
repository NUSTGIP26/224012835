package com.example.potholemapper.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.example.potholemapper.data.PotholeRepository

class PotholeViewModelFactory(
    private val repository: PotholeRepository
) : ViewModelProvider.Factory {
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(PotholeViewModel::class.java)) {
            @Suppress("UNCHECKED_CAST")
            return PotholeViewModel(repository) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
    }
}
