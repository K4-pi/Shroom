package com.example.shroom.ui.stats

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import com.example.shroom.R
import com.example.shroom.data.Edibility
import com.example.shroom.data.MushroomTome
import com.example.shroom.data.ShroomPoint
import com.example.shroom.data.ShroomPointDb
import com.example.shroom.databinding.FragmentStatsBinding
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class StatsFragment : Fragment() {
    private var _binding: FragmentStatsBinding? = null
    private val binding get() = _binding!!

    /**
     * @brief Inflates the ledger screen.
     * @param inflater Inflater from the parent fragment.
     * @param container Parent view group to inflate into (or null).
     * @param savedInstanceState Previous instance state, or null.
     * @return Root view of the stats layout.
     */
    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        _binding = FragmentStatsBinding.inflate(inflater, container, false)
        return binding.root
    }

    /**
     * @brief Reloads the ledger every time the tab becomes visible.
     * @return Nothing.
     */
    override fun onResume() {
        super.onResume()
        refresh()
    }

    /**
     * @brief Reloads the ledger when the bottom navigation shows the tab again.
     * @brief Hidden tabs stay resumed, so onResume alone never refreshes them.
     * @param hidden True when the fragment was just hidden.
     * @return Nothing.
     */
    override fun onHiddenChanged(hidden: Boolean) {
        super.onHiddenChanged(hidden)
        if (!hidden) refresh()
    }

    /**
     * @brief Reads all saved finds off the main thread and updates the rows.
     * @return Nothing; the screen is filled once the query finishes.
     */
    private fun refresh() {
        viewLifecycleOwner.lifecycleScope.launch {
            val points = withContext(Dispatchers.IO) {
                ShroomPointDb.get(requireContext()).all()
            }
            if (!isAdded) return@launch
            showStats(points)
        }
    }

    /**
     * @brief Counts finds per edibility and species and fills the text rows.
     * @param points All finds currently stored in the database.
     * @return Nothing.
     */
    private fun showStats(points: List<ShroomPoint>) {
        val mushrooms = points.mapNotNull { MushroomTome.byId(it.mushroomId) }
        val edible = mushrooms.count { it.edibility == Edibility.Edible }
        val caution = mushrooms.count { it.edibility == Edibility.Caution }
        val poisonous = mushrooms.count { it.edibility == Edibility.Poisonous }
        val photos = points.count { it.photoPath != null }
        val top = mushrooms.groupingBy { it.commonName }.eachCount().maxByOrNull { it.value }

        binding.statsTotal.text = getString(R.string.stats_total_format, points.size)
        binding.statsChart.setCounts(edible, caution, poisonous)
        binding.statsEdible.text = getString(R.string.stats_edible_format, edible)
        binding.statsCaution.text = getString(R.string.stats_caution_format, caution)
        binding.statsPoisonous.text = getString(R.string.stats_poisonous_format, poisonous)
        binding.statsPhotos.text = getString(R.string.stats_photos_format, photos)
        binding.statsTop.text = if (top == null) {
            getString(R.string.stats_none)
        } else {
            getString(R.string.stats_top_format, top.key, top.value)
        }
    }

    /**
     * @brief Releases view binding when the ledger view goes away.
     * @return Nothing.
     */
    override fun onDestroyView() {
        _binding = null
        super.onDestroyView()
    }
}
