package com.example.shroom

import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.WindowCompat
import androidx.fragment.app.Fragment
import androidx.fragment.app.commitNow
import com.example.shroom.databinding.ActivityMainBinding
import com.example.shroom.ui.glossary.GlossaryFragment
import com.example.shroom.ui.map.MapFragment
import com.example.shroom.ui.stats.StatsFragment

class MainActivity : AppCompatActivity() {
    private lateinit var binding: ActivityMainBinding

    /**
     * @brief Inflates the shell UI and shows the map tab on cold start.
     * @param savedInstanceState Previous instance state, or null on cold start.
     * @return Nothing.
     */
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, true)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        if (savedInstanceState == null) {
            supportFragmentManager.commitNow {
                replace(R.id.nav_host, MapFragment(), TAG_MAP)
            }
        }

        binding.bottomNav.setOnItemSelectedListener { item ->
            when (item.itemId) {
                R.id.nav_map -> {
                    showFragment(TAG_MAP) { MapFragment() }
                    true
                }
                R.id.nav_glossary -> {
                    showFragment(TAG_GLOSSARY) { GlossaryFragment() }
                    true
                }
                R.id.nav_stats -> {
                    showFragment(TAG_STATS) { StatsFragment() }
                    true
                }
                else -> false
            }
        }
    }

    /**
     * @brief Shows the bottom-nav fragment for the given tag, creating it
     * @brief once and then reusing it via hide/show.
     * @param tag Fragment tag used for fragment-manager lookup.
     * @param factory Factory creating the fragment if it does not exist yet.
     * @return Nothing.
     */
    private fun showFragment(tag: String, factory: () -> Fragment) {
        val existing = supportFragmentManager.findFragmentByTag(tag)
        if (existing != null && existing.isVisible) return

        supportFragmentManager.commitNow {
            supportFragmentManager.fragments
                .filter { it.tag in setOf(TAG_MAP, TAG_GLOSSARY, TAG_STATS) }
                .forEach { hide(it) }
            if (existing != null) {
                show(existing)
            } else {
                add(R.id.nav_host, factory(), tag)
            }
        }
    }

    companion object {
        private const val TAG_MAP = "map"
        private const val TAG_GLOSSARY = "glossary"
        private const val TAG_STATS = "stats"
    }
}
