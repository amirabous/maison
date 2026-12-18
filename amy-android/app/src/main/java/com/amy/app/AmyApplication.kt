package com.amy.app

import android.app.Application
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import com.amy.app.data.Network
import com.amy.app.data.Session
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions

/**
 * Runs once when the app starts.
 * Firebase is set up with the SAME public project settings as the website (environment.ts),
 * so people sign in with the same accounts on the phone and on the website.
 */
class AmyApplication : Application(), SingletonImageLoader.Factory {
    override fun onCreate() {
        super.onCreate()
        if (FirebaseApp.getApps(this).isEmpty()) {
            val options = FirebaseOptions.Builder()
                .setApiKey("AIzaSyBhBHXv-uPFQlWxLAtMtyeVXRCdFe-fgAc")
                .setProjectId("maison-8a11f")
                .setApplicationId("1:5736101539:web:16aa3dececc36cd5dcb116")
                .setGcmSenderId("5736101539")
                .setStorageBucket("maison-8a11f.firebasestorage.app")
                .build()
            FirebaseApp.initializeApp(this, options)
        }
        Session.start()
    }

    /** Photos are loaded with the same HTTP client as the API. */
    override fun newImageLoader(context: PlatformContext): ImageLoader =
        ImageLoader.Builder(context)
            .components { add(OkHttpNetworkFetcherFactory(callFactory = { Network.http })) }
            .build()
}
