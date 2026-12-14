package ru.coffeego

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Test
import ru.coffeego.ui.ProfilePhoto
import java.io.File

class PhotoTest {
    @Test fun selectedPhotoIsSavedAtAvatarSizeAndInvalidFileKeepsIt() {
        val ctx=InstrumentationRegistry.getInstrumentation().targetContext
        val input=File(ctx.cacheDir,"test-image.png")
        val image=Bitmap.createBitmap(900,600,Bitmap.Config.ARGB_8888)
        input.outputStream().use { image.compress(Bitmap.CompressFormat.PNG,100,it) }
        val avatar=ProfilePhoto.file(ctx)
        val old=if(avatar.exists()) avatar.readBytes() else null
        try {
            ProfilePhoto.save(ctx,Uri.fromFile(input))
            val saved=BitmapFactory.decodeFile(avatar.path)
            assertEquals(240,saved.width); assertEquals(240,saved.height)
            val bytes=avatar.readBytes()
            input.writeText("bad")
            assertTrue(runCatching { ProfilePhoto.save(ctx,Uri.fromFile(input)) }.isFailure)
            assertArrayEquals(bytes,avatar.readBytes())
        } finally { input.delete(); if(old==null) avatar.delete() else avatar.writeBytes(old) }
    }
}
