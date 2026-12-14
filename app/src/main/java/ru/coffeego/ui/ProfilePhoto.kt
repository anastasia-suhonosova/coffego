package ru.coffeego.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.util.AtomicFile
import java.io.File

/** В профиле сохраняется небольшая копия выбранного фото, доступная без сети. */
object ProfilePhoto {
    fun file(context:Context)=File(context.filesDir,"avatar-${ru.coffeego.data.Accounts.current(context)}.jpg")
    fun save(context:Context,uri:Uri) {
        val resolver=context.contentResolver
        val bounds=BitmapFactory.Options().apply { inJustDecodeBounds=true }
        resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it,null,bounds) }
        require(bounds.outWidth>0 && bounds.outHeight>0)
        var sample=1
        while(maxOf(bounds.outWidth,bounds.outHeight)/sample>768) sample*=2
        val options=BitmapFactory.Options().apply { inSampleSize=sample }
        val bitmap=requireNotNull(resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it,null,options) })
        val rotation=runCatching { resolver.openInputStream(uri)?.use { when(ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION,1)) {
                    ExifInterface.ORIENTATION_ROTATE_90 -> 90
                    ExifInterface.ORIENTATION_ROTATE_180 -> 180
                    ExifInterface.ORIENTATION_ROTATE_270 -> 270
                    else -> 0
                } } }.getOrNull() ?: 0
        val side=minOf(bitmap.width,bitmap.height)
        val square=Bitmap.createBitmap(bitmap,(bitmap.width-side)/2,(bitmap.height-side)/2,side,side,
            Matrix().apply { postRotate(rotation.toFloat()) },true)
        val small=Bitmap.createScaledBitmap(square,minOf(240,side),minOf(240,side),true)
        val out=AtomicFile(file(context))
        val stream=out.startWrite()
        try {
            check(small.compress(Bitmap.CompressFormat.JPEG,88,stream))
            out.finishWrite(stream)
        } catch(e:Exception) { out.failWrite(stream); throw e }
    }
}
