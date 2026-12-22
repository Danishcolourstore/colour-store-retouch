package com.colourstore.retouch

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Bundle
import android.provider.MediaStore
import android.widget.Button
import android.widget.ImageView
import android.widget.RadioButton
import android.widget.SeekBar
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : AppCompatActivity() {

    private lateinit var imageView: ImageView
    private var originalBitmap: Bitmap? = null
    private var processedBitmap: Bitmap? = null
    private var showingProcessed = false
    private var intensity = 0.5f

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        try {
            setContentView(R.layout.activity_main)

            imageView = findViewById(R.id.imageView)

            findViewById<Button>(R.id.btnImport).setOnClickListener { importImage() }
            findViewById<Button>(R.id.btnRetouch).setOnClickListener { applyRetouch() }
            findViewById<Button>(R.id.btnBeforeAfter).setOnClickListener { toggleBeforeAfter() }
            findViewById<Button>(R.id.btnExport).setOnClickListener { export() }

            findViewById<RadioButton>(R.id.modeB).isEnabled = false
            findViewById<RadioButton>(R.id.modeA).isChecked = true

            findViewById<SeekBar>(R.id.intensity).setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                    intensity = progress / 100f
                }
                override fun onStartTrackingTouch(seekBar: SeekBar?) {}
                override fun onStopTrackingTouch(seekBar: SeekBar?) {}
            })

            Toast.makeText(this, "App started — safe mode (no MediaPipe)", Toast.LENGTH_SHORT).show()
        } catch (t: Throwable) {
            t.printStackTrace()
            Toast.makeText(this, "Startup error: ${t.message}", Toast.LENGTH_LONG).show()
        }
    }

    private fun importImage() {
        val intent = Intent(Intent.ACTION_PICK, MediaStore.Images.Media.EXTERNAL_CONTENT_URI)
        startActivityForResult(intent, 1)
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode != 1 || resultCode != RESULT_OK || data == null) return

        val uri: Uri = data.data ?: return
        try {
            // First pass: measure size without loading the full bitmap
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, bounds)
            }

            val maxSide = 3000
            var sample = 1
            while (bounds.outWidth / sample > maxSide || bounds.outHeight / sample > maxSide) {
                sample *= 2
            }

            val opts = BitmapFactory.Options().apply {
                inSampleSize = sample
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }

            originalBitmap?.recycle()
            originalBitmap = contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, opts)
            }

            if (originalBitmap == null) {
                Toast.makeText(this, "Could not decode image", Toast.LENGTH_LONG).show()
                return
            }

            imageView.setImageBitmap(originalBitmap)
            processedBitmap?.recycle()
            processedBitmap = null
            showingProcessed = false
            Toast.makeText(
                this,
                "Imported ${originalBitmap!!.width}x${originalBitmap!!.height} (downsampled if needed)",
                Toast.LENGTH_SHORT
            ).show()
        } catch (t: Throwable) {
            t.printStackTrace()
            Toast.makeText(this, "Import failed: ${t.message}", Toast.LENGTH_LONG).show()
        }
    }

    private fun applyRetouch() {
        Toast.makeText(this, "Retouch still disabled in this safe build", Toast.LENGTH_LONG).show()
    }

    private fun toggleBeforeAfter() {
        if (showingProcessed && originalBitmap != null) {
            imageView.setImageBitmap(originalBitmap)
            showingProcessed = false
        } else if (processedBitmap != null) {
            imageView.setImageBitmap(processedBitmap)
            showingProcessed = true
        } else {
            Toast.makeText(this, "No processed image yet", Toast.LENGTH_SHORT).show()
        }
    }

    private fun export() {
        val bmp = if (showingProcessed) processedBitmap else originalBitmap
        if (bmp == null) {
            Toast.makeText(this, "Nothing to export", Toast.LENGTH_SHORT).show()
            return
        }
        try {
            val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
            val dir = getExternalFilesDir(null) ?: filesDir
            val file = File(dir, "retouch_${stamp}.jpg")
            FileOutputStream(file).use { out ->
                bmp.compress(Bitmap.CompressFormat.JPEG, 95, out)
            }
            Toast.makeText(
                this,
                "Exported ${bmp.width}x${bmp.height} to\n${file.absolutePath}",
                Toast.LENGTH_LONG
            ).show()
        } catch (e: Exception) {
            Toast.makeText(this, "Export failed: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }
}
