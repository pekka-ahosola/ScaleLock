package com.ahosola.scalelock

import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import com.ahosola.scalelock.databinding.ActivityPrivacyBinding

class PrivacyActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val binding = ActivityPrivacyBinding.inflate(layoutInflater)
        setContentView(binding.root)
        binding.root.padForSystemBars()
        binding.btnClose.setOnClickListener { finish() }
    }
}
