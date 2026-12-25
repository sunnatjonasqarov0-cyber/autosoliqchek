package uz.autosoliq.chek

import android.content.Context
import android.net.Uri
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage

object QrScannerHelper {

    private val scanner by lazy {
        val options = BarcodeScannerOptions.Builder()
            .setBarcodeFormats(Barcode.FORMAT_QR_CODE)
            .build()
        BarcodeScanning.getClient(options)
    }

    fun scanImageUri(
        context: Context,
        uri: Uri,
        sourceLabel: String,
        forceResend: Boolean = false,
        onResult: ((foundFiscalLink: Boolean, errorMessage: String?) -> Unit)? = null
    ) {
        val image = try {
            InputImage.fromFilePath(context, uri)
        } catch (e: Exception) {
            onResult?.invoke(false, "Rasmni o'qib bo'lmadi: ${e.localizedMessage}")
            return
        }

        scanner.process(image)
            .addOnSuccessListener { barcodes ->
                var foundAny = false
                for (barcode in barcodes) {
                    val value = barcode.rawValue ?: barcode.url?.url ?: continue
                    if (ChekManager.processText(context, value, sourceLabel, forceResend)) {
                        foundAny = true
                    }
                }
                onResult?.invoke(foundAny, null)
            }
            .addOnFailureListener { e ->
                onResult?.invoke(false, "QR skanerlash xatosi: ${e.localizedMessage}")
            }
    }
}
