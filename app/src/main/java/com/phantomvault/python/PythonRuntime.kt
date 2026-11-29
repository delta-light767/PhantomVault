package com.phantomvault.python

import android.content.Context
import com.chaquo.python.Python
import com.chaquo.python.android.AndroidPlatform
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Embedded Python runner. Execution happens off the UI thread.
 * This is a coding runtime, not a security sandbox for untrusted scripts.
 */
object PythonRuntime {
    private val startupLock = Any()

    private fun ensureStarted(context: Context) {
        if (!Python.isStarted()) {
            synchronized(startupLock) {
                if (!Python.isStarted()) {
                    Python.start(AndroidPlatform(context.applicationContext))
                }
            }
        }
    }

    suspend fun execute(context: Context, source: String): String = withContext(Dispatchers.IO) {
        ensureStarted(context)
        Python.getInstance()
            .getModule("runner")
            .callAttr("run_code", source)
            .toString()
    }
}
