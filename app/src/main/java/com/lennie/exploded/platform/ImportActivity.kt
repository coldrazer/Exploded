package com.lennie.exploded.platform

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import com.lennie.exploded.AppGraph
import com.lennie.exploded.data.LocalFiles
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class ImportActivity : Activity() {
    companion object {
        fun picker() = Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*")
    }

    @Suppress("DEPRECATION")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) runCatching { startActivityForResult(picker(), 1) }.onFailure { finish() }
    }

    @Deprecated("System picker result")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        val uri = data?.data
        if (requestCode == 1 && resultCode == RESULT_OK && uri != null) {
            val app = applicationContext
            val graph = AppGraph.get()
            val request = intent.getLongExtra("request", -1)
            graph.scope.launch {
                try {
                    val asset = withContext(Dispatchers.IO) {
                        val copy = LocalFiles.copy(app, uri)
                        try {
                            LocalFiles.read(copy)
                        } catch (e: Exception) {
                            copy.delete()
                            throw e
                        }
                    }
                    graph.store.displayAsset(asset, request)
                } catch (e: Exception) {
                    Toast.makeText(app, "Cannot open file. Check format and size.", Toast.LENGTH_LONG).show()
                } finally {
                    finish()
                }
            }
        } else {
            finish()
        }
    }
}
