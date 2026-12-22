package com.colourstore.retouch

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Bundle
import android.provider.MediaStore
import android.widget.Button
import android.widget.ImageView
import android.widget.RadioGroup
import android.widget.SeekBar
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import java.io.FileOutputStream

class MainActivity : AppCompatActivity() {

    private lateinit var imageView: ImageView
    private var originalBitmap: Bitmap? = null
    private var processedBitmap: Bitmap? = null
    private var showingProcessed = false
    private var intensity = 0.5f
    private var useModeA = true

    private val classical = ClassicalRetoucher(this)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        imageView = findViewById(R.id.imageView)

        findViewById<Button>(R.id.btnImport).setOnClickListener { importImage() }
        findViewById<Button>(R.id.btnRetouch).setOnClickListener { applyRetouch() }
        findViewById<Button>(R.id.btnBeforeAfter).setOnClickListener { toggleBeforeAfter() }
        findViewById<Button>(R.id.btnExport).setOnClickListener { export() }

        findViewById<RadioGroup>(R.id.modeGroup).setOnCheckedChangeListener { _, checkedId ->
            useModeA = checkedId == R.id.modeA
        }

        findViewById<SeekBar>(R.id.intensity).setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                intensity = progress / 100f
            }
            override fun onStartTrackingTouch(seekBar: SeekBar?) {}
            override fun onStopTrackingTouch(seekBar: SeekBar?) {}
        })
    }

    private fun importImage() {
        val intent = Intent(Intent.ACTION_PICK, MediaStore.Images.Media.EXTERNAL_CONTENT_URI)
        startActivityForResult(intent, 1)
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == 1 && resultCode == RESULT_OK && data != null) {
            val uri: Uri? = data.data
            uri?.let {
                contentResolver.openInputStream(it)?.use { stream ->
                    originalBitmap = BitmapFactory.decodeStream(stream)
                    imageView.setImageBitmap(originalBitmap)
                    processedBitmap = null
                    showingProcessed = false
                }
            }
        }
    }

    private fun applyRetouch() {
        val src = originalBitmap ?: return
        if (!useModeA) {
            Toast.makeText(this, "Mode B (ABPN) not yet implemented. Using Mode A.", Toast.LENGTH_LONG).show()
        }
        // Mode A classical
        processedBitmap = classical.process(src, intensity)
        imageView.setImageBitmap(processedBitmap)
        showingProcessed = true
    }

    private fun toggleBeforeAfter() {
        if (showingProcessed && originalBitmap != null) {
            imageView.setImageBitmap(originalBitmap)
            showingProcessed = false
        } else if (processedBitmap != null) {
            imageView.setImageBitmap(processedBitmap)
            showingProcessed = true
        }
    }

    private fun export() {
        val bmp = if (showingProcessed) processedBitmap else originalBitmap
        bmp?.let {
            try {
                val file = java.io.File(getExternalFilesDir(null), "retouch_export.jpg")
                FileOutputStream(file).use { out ->
                    it.compress(Bitmap.CompressFormat.JPEG, 95, out)
                }
                Toast.makeText(this, "Exported to ${file.absolutePath}", Toast.LENGTH_LONG).show()
            } catch (e: Exception) {
                Toast.makeText(this, "Export failed: ${e.message}", Toast.LENGTH_SHORT).show()
            }
        }
    }
}
