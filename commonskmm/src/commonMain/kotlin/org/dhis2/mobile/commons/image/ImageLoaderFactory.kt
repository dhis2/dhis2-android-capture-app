package org.dhis2.mobile.commons.image

import coil3.ImageLoader
import coil3.PlatformContext
import coil3.request.crossfade

/**
 * Builds the Coil [ImageLoader] shared by all screens.
 *
 * Every image the app shows is a local file (profile pictures, icons, signatures) or a resource,
 * so the loader only adds what all screens share: a crossfade when the image arrives. The memory
 * cache keeps Coil's default size. The Android app installs it as Coil's singleton
 * (`SingletonImageLoader.Factory` in `App`), so `AsyncImage` in Compose and `ImageView.load` in
 * views both use it there. Other platforms still use Coil's default loader until their entry point
 * installs this one.
 */
fun createImageLoader(context: PlatformContext): ImageLoader =
    ImageLoader
        .Builder(context)
        .crossfade(true)
        .build()
