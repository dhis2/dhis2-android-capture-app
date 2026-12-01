package org.dhis2.commons.image

import android.content.Context
import android.graphics.Bitmap
import android.widget.ImageView
import androidx.annotation.DrawableRes
import coil3.SingletonImageLoader
import coil3.load
import coil3.request.ImageRequest
import coil3.request.allowHardware
import coil3.request.error
import coil3.request.fallback
import coil3.request.placeholder
import coil3.request.transformations
import coil3.size.Scale
import coil3.toBitmap
import coil3.transform.CircleCropTransformation

/**
 * Loads [data] (a `File`, a path, a drawable resource id…) into this view, cropped to a circle.
 *
 * [placeholder] is shown while loading, [error] when the image cannot be loaded and [fallback]
 * when [data] is null. Views call this instead of Coil directly, so the image library is used in
 * one place only.
 */
fun ImageView.loadCircular(
    data: Any?,
    @DrawableRes placeholder: Int? = null,
    @DrawableRes error: Int? = null,
    @DrawableRes fallback: Int? = null,
) {
    load(data) {
        transformations(CircleCropTransformation())
        placeholder?.let { placeholder(it) }
        error?.let { error(it) }
        fallback?.let { fallback(it) }
    }
}

/**
 * Loads [data] as a software [Bitmap] of [sizePx] × [sizePx] cropped to a circle (the image fills
 * the square before the crop, so non-square photos are not shrunk), for places that
 * need the bitmap itself instead of a view (map markers). [onLoaded] runs on the main thread and is
 * not called if the image cannot be loaded.
 */
fun Context.loadCircularBitmap(
    data: Any?,
    sizePx: Int,
    onLoaded: (Bitmap) -> Unit,
) {
    val request =
        ImageRequest
            .Builder(this)
            .data(data)
            .size(sizePx)
            .scale(Scale.FILL)
            .transformations(CircleCropTransformation())
            .allowHardware(false)
            .target(onSuccess = { image -> onLoaded(image.toBitmap()) })
            .build()
    SingletonImageLoader.get(this).enqueue(request)
}
