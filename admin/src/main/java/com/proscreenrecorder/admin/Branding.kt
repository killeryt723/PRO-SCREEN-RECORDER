package com.proscreenrecorder.admin

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.io.ByteArrayOutputStream

private const val LOGO_PATH = "branding/res/drawable-nodpi/brand_logo.png"
private const val NAME_PATH = "branding/name.txt"
private const val LOGO_SIZE = 864

/** The middle square of the chosen picture, shrunk to icon size. */
private fun squareLogo(activity: AdminActivity, uri: Uri): Bitmap? = runCatching {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    activity.contentResolver.openInputStream(uri)!!.use { BitmapFactory.decodeStream(it, null, bounds) }
    val options = BitmapFactory.Options()
    options.inSampleSize = maxOf(1, minOf(bounds.outWidth, bounds.outHeight) / (LOGO_SIZE * 2))
    val full = activity.contentResolver.openInputStream(uri)!!.use { BitmapFactory.decodeStream(it, null, options) }!!
    val side = minOf(full.width, full.height)
    val square = Bitmap.createBitmap(full, (full.width - side) / 2, (full.height - side) / 2, side, side)
    // Launchers cut icons into circles and squircles: keep the picture inside the part they show,
    // on its own corner colour.
    val framed = Bitmap.createBitmap(LOGO_SIZE, LOGO_SIZE, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(framed)
    val corner = square.getPixel(1, 1)
    canvas.drawColor(if (android.graphics.Color.alpha(corner) < 255) android.graphics.Color.WHITE else corner)
    val edge = (LOGO_SIZE * 0.18f).toInt()
    canvas.drawBitmap(square, null, Rect(edge, edge, LOGO_SIZE - edge, LOGO_SIZE - edge), Paint(Paint.FILTER_BITMAP_FLAG))
    framed
}.getOrNull()

@Composable
fun AdminActivity.BrandPage() {
    var name by remember { mutableStateOf("") }
    var logo by remember { mutableStateOf<Bitmap?>(null) }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            logo = squareLogo(this, uri)
            if (logo == null) status = "Ye photo nahi khul payi"
        }
    }
    SoftPanel {
        Text("App ka naam", fontWeight = FontWeight.Bold)
        OutlinedTextField(name, { name = it.take(30) }, Modifier.fillMaxWidth(), label = { Text("Naya naam (khaali = same)") }, singleLine = true)
        Text("Logo", fontWeight = FontWeight.Bold)
        logo?.let { Image(it.asImageBitmap(), "Naya logo", Modifier.size(96.dp)) }
        OutlinedButton(onClick = { pick.launch("image/*") }) { Text("Photo chuno") }
        Text(
            "Phone ke icon aur naam naye version ke saath badalte hain: save ke baad saare tests chalte hain " +
                "(lagbhag ek ghanta), phir users ko update aata hai.",
            fontSize = 12.sp,
        )
        Button(
            onClick = {
                val newName = name.filterNot { it in "<>&\"'@?\\{}$" }.trim()
                val picture = logo
                github("Save ho raha hai…", { api ->
                    if (newName.isNotEmpty()) api.writeFile(NAME_PATH, newName.toByteArray(), "App name from the admin app [skip ci]")
                    if (picture != null) {
                        val png = ByteArrayOutputStream().also { picture.compress(Bitmap.CompressFormat.PNG, 100, it) }
                        api.writeFile(LOGO_PATH, png.toByteArray(), "App logo from the admin app [skip ci]")
                    }
                    val what = listOfNotNull(
                        "• App ka naya naam: $newName".takeIf { newName.isNotEmpty() },
                        "• App ka naya logo".takeIf { picture != null },
                    ).joinToString("\n")
                    val english = listOfNotNull(
                        "• New app name: $newName".takeIf { newName.isNotEmpty() },
                        "• New app logo".takeIf { picture != null },
                    ).joinToString("\n")
                    api.writeWhatsNew(what, "main", english)
                    api.buildAndPublish()
                    TokenStore.record(this@BrandPage, what.replace("\n", "; "))
                }) {
                    // The heading inside the app follows the new name once published.
                    if (newName.isNotEmpty()) edit(draft.copy(appTitle = newName))
                    name = ""
                    logo = null
                    status = "Save ho gaya, naya version ban raha hai. App ke andar ke heading ke liye ✎ menu mein \"Publish\" bhi dabao."
                }
            },
            enabled = !busy && (name.isNotBlank() || logo != null),
        ) { Text("Save aur naya version banao") }
    }
}
