package org.dhis2.mobile.commons.image

import coil3.ImageLoader
import coil3.PlatformContext
import coil3.request.crossfade

/**
 * Builds the single Coil [ImageLoader] the app uses, on every platform.
 *
 * Every image the app shows is a local file (profile pictures, icons, signatures) or a resource,
 * so the loader only adds what all screens share: a crossfade when the image arrives. The memory
 * cache keeps Coil's default size. The app sets it as Coil's singleton (`SingletonImageLoader`), so
 * `AsyncImage` in Compose and `ImageView.load` in views both use it.
 */
fun createImageLoader(context: PlatformContext): ImageLoader =
    ImageLoader
        .Builder(context)
        .crossfade(true)
        .build()
