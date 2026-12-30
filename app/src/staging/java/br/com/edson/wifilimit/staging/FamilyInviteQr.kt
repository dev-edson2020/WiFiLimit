package br.com.edson.wifilimit.staging

import android.graphics.Bitmap
import android.graphics.Color
import br.com.edson.wifilimit.family.PairingInput
import br.com.edson.wifilimit.family.PairingTicket
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter

/** Encodes only the existing short-lived, one-use invite. No server token or personal data.
 * Render inside the protected activity, never log/save/share the QR image. */
internal object FamilyInviteQr {
    fun render(ticket: PairingTicket): Bitmap {
        val payload="${ticket.id}:${ticket.secretForTransfer()}"
        require(PairingInput.parse(payload)!=null)
        val matrix=QRCodeWriter().encode(payload,BarcodeFormat.QR_CODE,480,480,
            mapOf(EncodeHintType.MARGIN to 4))
        val pixels=IntArray(matrix.width*matrix.height)
        for(y in 0 until matrix.height) for(x in 0 until matrix.width)
            pixels[y*matrix.width+x]=if(matrix[x,y]) Color.BLACK else Color.WHITE
        return Bitmap.createBitmap(pixels,matrix.width,matrix.height,Bitmap.Config.ARGB_8888)
    }
}
