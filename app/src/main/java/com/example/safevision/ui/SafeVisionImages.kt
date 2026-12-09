package com.example.safevision.ui

import android.content.Context
import android.widget.ImageView
import coil.ImageLoader
import coil.decode.SvgDecoder
import coil.request.ImageRequest

object SafeVisionImages {
    @Volatile
    private var imageLoader: ImageLoader? = null

    fun load(context: Context, imageView: ImageView, assetName: String) {
        val loader = imageLoader ?: synchronized(this) {
            imageLoader ?: ImageLoader.Builder(context.applicationContext)
                .components { add(SvgDecoder.Factory()) }
                .build()
                .also { imageLoader = it }
        }
        loader.enqueue(
            ImageRequest.Builder(context)
                .data("file:///android_asset/$assetName")
                .target(imageView)
                .build()
        )
    }
}
