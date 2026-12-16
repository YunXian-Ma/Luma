package com.luma.core.designsystem

import android.os.Build
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.gif.AnimatedImageDecoder
import coil3.gif.GifDecoder
import coil3.request.crossfade
import coil3.video.VideoFrameDecoder

/** 全局共享的 Coil 图片加载器：支持动态 GIF（图库循环动画）与视频封面帧解码。 */
fun lumaImageLoader(context: PlatformContext): ImageLoader = ImageLoader.Builder(context)
    .components {
        if (Build.VERSION.SDK_INT >= 28) add(AnimatedImageDecoder.Factory()) else add(GifDecoder.Factory())
        add(VideoFrameDecoder.Factory())
    }
    .crossfade(true)
    .build()
