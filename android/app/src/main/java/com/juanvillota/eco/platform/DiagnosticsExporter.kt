package com.juanvillota.eco.platform

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import java.io.File

/** Writes diagnostics to app-private storage and shares them with a chooser. */
class DiagnosticsExporter(private val context: Context) {
    fun export(json: String, csv: String): File {
        val dir = File(context.filesDir, "diagnostics").apply { mkdirs() }
        val jsonFile = File(dir, "eco-diagnostics.json")
        jsonFile.writeText(json)
        File(dir, "eco-events.csv").writeText(csv)
        return jsonFile
    }

    fun shareIntent(file: File): Intent {
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file,
        )
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "application/json"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, "Diagnóstico de Eco")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        return Intent.createChooser(send, "Exportar diagnóstico").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }
}
