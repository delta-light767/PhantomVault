package com.phantomvault

import android.app.Application
import com.phantomvault.security.BrowserCache
import com.phantomvault.security.TempFiles

class PhantomApp : Application() {
    override fun onCreate() {
        super.onCreate()
        // Remove any plaintext leftovers from a previous crash or kill.
        TempFiles.clear(this)
        BrowserCache.clear(this)
    }
}
