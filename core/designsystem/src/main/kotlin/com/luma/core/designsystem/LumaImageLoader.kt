package com.luma.core.designsystem

import android.os.Build
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.gif.AnimatedImageDecoder
import coil3.gif.GifDecoder
import coil3.request.crossfade
import coil3.video.VideoFrameDecoder

/** App-wide Coil loader: animated GIFs (gallery loops) and video poster frames. */
fun lumaImageLoader(context: PlatformContext): ImageLoader = ImageLoader.Builder(context)
    .components {
        if (Build.VERSION.SDK_INT >= 28) add(AnimatedImageDecoder.Factory()) else add(GifDecoder.Factory())
        add(VideoFrameDecoder.Factory())
    }
    .crossfade(true)
    .build()
