package com.example.shroom.ui.map

import android.content.Context
import android.view.LayoutInflater
import androidx.core.view.isVisible
import com.example.shroom.R
import com.example.shroom.data.ShroomPoint
import com.example.shroom.databinding.InfoWindowDeletePointBinding
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.OverlayWithIW
import org.osmdroid.views.overlay.infowindow.InfoWindow
import java.text.DateFormat
import java.util.Date

/**
 * @brief Info window shown above a saved point's marker, offering the
 * @brief tome detail view and a delete action.
 * @param context Context used to inflate the window's content view.
 * @param mapView Map view this window belongs to.
 * @param onDetails Invoked when the user presses the window's detail control.
 * @param onDelete Invoked when the user presses the window's delete control.
 */
class DeletePointInfoWindow(
    context: Context,
    mapView: MapView,
    private val onDetails: () -> Unit,
    private val onDelete: () -> Unit,
) : InfoWindow(
    InfoWindowDeletePointBinding.inflate(LayoutInflater.from(context)).root,
    mapView,
) {
    private val windowBinding = InfoWindowDeletePointBinding.bind(mView!!)
    private val dateFormat = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT)

    /**
     * @brief Fills the window's texts from the marker it was opened for
     * @brief and binds its detail and delete controls.
     * @param item Overlay the window was opened for (a saved point's marker).
     */
    override fun onOpen(item: Any?) {
        val marker = item as? OverlayWithIW ?: return
        windowBinding.twiwTitle.text = marker.title
        windowBinding.twiwLatin.text = marker.subDescription
        val point = marker.relatedObject as? ShroomPoint
        val hasDate = point != null && point.createdAt > 0
        windowBinding.twiwDate.isVisible = hasDate
        if (point != null && hasDate) {
            windowBinding.twiwDate.text = dateFormat.format(Date(point.createdAt))
        }
        windowBinding.btnwiwiDetails.setImageResource(R.drawable.ic_menu_book)
        windowBinding.btnwiwiDelete.setImageResource(R.drawable.ic_close)
        windowBinding.btnwiwiDetails.setOnClickListener { onDetails() }
        windowBinding.btnwiwiDelete.setOnClickListener { onDelete() }
    }

    /**
     * @brief Tear-down hook called when the window closes.
     */
    override fun onClose() = Unit
}
