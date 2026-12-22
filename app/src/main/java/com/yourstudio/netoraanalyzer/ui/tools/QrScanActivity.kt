package com.yourstudio.netoraanalyzer.ui.tools

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.result.contract.ActivityResultContract
import com.google.zxing.BarcodeFormat
import com.journeyapps.barcodescanner.DecoratedBarcodeView
import com.journeyapps.barcodescanner.DefaultDecoderFactory
import com.yourstudio.netoraanalyzer.R
import com.yourstudio.netoraanalyzer.base.BaseActivity

/** Camera view that returns the first QR code it sees. The caller must hold camera access. */
class QrScanActivity : BaseActivity() {

    private lateinit var barcodeView: DecoratedBarcodeView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_qr_scan)
        setupToolbar(R.string.tool_wifi_qr)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        barcodeView = findViewById(R.id.barcodeView)
        barcodeView.setStatusText(getString(R.string.qr_scan_hint))
        barcodeView.barcodeView.decoderFactory = DefaultDecoderFactory(listOf(BarcodeFormat.QR_CODE))
        barcodeView.decodeSingle { result ->
            setResult(Activity.RESULT_OK, Intent().putExtra(EXTRA_TEXT, result.text))
            finish()
        }
    }

    override fun onResume() {
        super.onResume()
        barcodeView.resume()
    }

    override fun onPause() {
        // Frees the camera for other apps.
        barcodeView.pause()
        super.onPause()
    }

    /** Null when the user went back without scanning. */
    class Contract : ActivityResultContract<Unit, String?>() {
        override fun createIntent(context: Context, input: Unit) = Intent(context, QrScanActivity::class.java)

        override fun parseResult(resultCode: Int, intent: Intent?): String? = intent?.getStringExtra(EXTRA_TEXT)
    }

    private companion object {
        const val EXTRA_TEXT = "text"
    }
}
