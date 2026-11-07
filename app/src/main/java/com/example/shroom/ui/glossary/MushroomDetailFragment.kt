package com.example.shroom.ui.glossary

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import com.example.shroom.R
import com.example.shroom.data.MushroomTome
import com.example.shroom.databinding.FragmentMushroomDetailBinding

class MushroomDetailFragment : Fragment() {
    private var _binding: FragmentMushroomDetailBinding? = null
    private val binding get() = _binding!!

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        _binding = FragmentMushroomDetailBinding.inflate(inflater, container, false)
        return binding.root
    }

    /**
     * @brief Binds the species' fields into the detail view.
     * @brief Prefers the captured photo when the fragment was given one.
     * @param view Inflated detail view.
     * @param savedInstanceState Previous instance state, or null.
     * @return Nothing.
     */
    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        binding.btnBack.setOnClickListener {
            parentFragmentManager.popBackStack()
        }

        val id = requireArguments().getString(ARG_ID).orEmpty()
        val mushroom = MushroomTome.byId(id) ?: run {
            parentFragmentManager.popBackStack()
            return
        }

        val photoPath = requireArguments().getString(ARG_PHOTO)
        val photo = photoPath?.let { decodeSampled(it) }
        if (photo != null) {
            binding.detailImageview.setImageBitmap(photo)
        } else {
            binding.detailImageview.setImageResource(mushroom.imageRes)
        }
        binding.detailCommonName.text = mushroom.commonName
        binding.detailLatinName.text = mushroom.latinName
        binding.detailHabitat.text = getString(R.string.habitat_label) + " · " + mushroom.habitat
        binding.detailSeason.text = getString(R.string.season_label) + " · " + mushroom.season
        binding.detailDescription.text = mushroom.description
        binding.detailAlchemist.text = mushroom.alchemistNote
        binding.detailLookalikes.text = mushroom.lookalikes
        binding.detailEdibility.text = edibilityLabel(requireContext(), mushroom.edibility)
        val seal = ContextCompat.getDrawable(requireContext(), R.drawable.bg_wax_seal)
            ?.mutate() as GradientDrawable
        seal.setColor(
            ContextCompat.getColor(requireContext(), edibilityColor(mushroom.edibility)),
        )
        binding.detailEdibility.background = seal
    }

    override fun onDestroyView() {
        _binding = null
        super.onDestroyView()
    }

    /**
     * @brief Decodes a captured image into a memory-friendly bitmap.
     * @brief Sampling caps the long edge around 1024 pixels.
     * @param path Absolute path of the image on disk.
     * @return Decoded bitmap, or null when the file is missing or unreadable.
     */
    private fun decodeSampled(path: String): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(path, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

        var sample = 1
        while (bounds.outWidth / (sample * 2) >= MAX_EDGE_PX ||
            bounds.outHeight / (sample * 2) >= MAX_EDGE_PX
        ) {
            sample *= 2
        }
        return BitmapFactory.decodeFile(
            path,
            BitmapFactory.Options().apply { inSampleSize = sample },
        )
    }

    companion object {
        private const val ARG_ID = "mushroom_id"
        private const val ARG_PHOTO = "photo_path"
        private const val MAX_EDGE_PX = 1024

        /**
         * @brief Creates a detail fragment for a tome species.
         * @param id Species id within the tome.
         * @param photoPath Optional captured photo overriding the tome illustration.
         * @return Configured fragment ready to commit.
         */
        fun newInstance(id: String, photoPath: String? = null) = MushroomDetailFragment().apply {
            arguments = Bundle().apply {
                putString(ARG_ID, id)
                putString(ARG_PHOTO, photoPath)
            }
        }
    }
}
