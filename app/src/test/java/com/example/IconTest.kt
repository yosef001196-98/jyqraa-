package com.example

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Shader
import android.graphics.drawable.Drawable
import androidx.core.content.res.ResourcesCompat
import androidx.test.core.app.ApplicationProvider
import java.io.File
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sign
import kotlin.math.sin
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Draws the real launcher icon resources, not a mock-up of them, through the same code path the
 * launcher uses: the adaptive icon on the squircle and the circle mask, at full size and at the
 * 48dp size a launcher actually draws, plus the legacy bitmap on API 25.
 *
 * A failure here means the icon a phone would show is wrong, so the images are the proof.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi")
class IconTest {

    private val ctx: Context get() = ApplicationProvider.getApplicationContext()

    private fun dir() = File(System.getProperty("user.dir"), "build/screenshots").apply { mkdirs() }

    private fun icon(res: Int): Drawable =
        ResourcesCompat.getDrawable(ctx.resources, res, ctx.theme)
            ?: throw IllegalStateException("no drawable for $res")

    private fun squircle(size: Int): Path {
        val path = Path()
        val r = size / 2f
        for (i in 0..720) {
            val a = 2 * Math.PI * i / 720
            val ca = cos(a)
            val sa = sin(a)
            val x = (r + r * sign(ca) * abs(ca).pow(0.5)).toFloat()
            val y = (r + r * sign(sa) * abs(sa).pow(0.5)).toFloat()
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        path.close()
        return path
    }

    private fun circle(size: Int): Path = Path().apply {
        addCircle(size / 2f, size / 2f, size / 2f, Path.Direction.CW)
    }

    /** The icon as a launcher shows it: masked, on a dark home screen. */
    private fun render(name: String, res: Int, size: Int, mask: Path?, scale: Int = 1) {
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        canvas.drawRect(
            0f, 0f, size.toFloat(), size.toFloat(),
            Paint().apply {
                shader = LinearGradient(
                    0f, 0f, 0f, size.toFloat(),
                    Color.rgb(34, 36, 42), Color.rgb(14, 15, 18), Shader.TileMode.CLAMP,
                )
            },
        )
        canvas.save()
        if (mask != null) canvas.clipPath(mask)
        val d = icon(res)
        d.setBounds(0, 0, size, size)
        d.draw(canvas)
        canvas.restore()

        val out = if (scale == 1) bmp else Bitmap.createScaledBitmap(
            bmp, size * scale, size * scale, false,
        )
        File(dir(), "$name.png").outputStream().use { out.compress(Bitmap.CompressFormat.PNG, 100, it) }
        File(dir(), "${name}_info.txt").writeText(
            "resource $res\ndrawn ${size}x${size}px, saved ${out.width}x${out.height}px\n" +
                "mask ${if (mask == null) "none (legacy bitmap)" else "squircle/circle"}\n",
        )
    }

    @Test
    fun adaptiveIconOnSquircle() = render("icon_squircle_432", R.mipmap.ic_launcher, 432, squircle(432))

    @Test
    fun adaptiveIconOnCircle() = render("icon_circle_432", R.mipmap.ic_launcher, 432, circle(432))

    /** 48dp is the size a launcher really draws; 4x nearest-neighbour so the pixels are honest. */
    @Test
    fun adaptiveIconAt48dp() = render("icon_48dp_squircle", R.mipmap.ic_launcher, 48, squircle(48), scale = 6)

    @Test
    fun adaptiveIconAt48dpCircle() = render("icon_48dp_circle", R.mipmap.ic_launcher, 48, circle(48), scale = 6)

    /** API 24-25 get the bitmap, which carries its own shape, so it is drawn unmasked. */
    @Test
    @Config(sdk = [25], qualifiers = "w411dp-h891dp-xxhdpi")
    fun legacyIconApi25() = render("icon_legacy_api25", R.mipmap.ic_launcher, 144, null, scale = 3)

    /** The adaptive icon with no mask at all, to see the art inside the 72dp safe zone. */
    @Test
    fun adaptiveIconUnmasked() {
        val size = 432
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        canvas.drawColor(Color.rgb(34, 36, 42))
        val d = icon(R.mipmap.ic_launcher)
        d.setBounds(0, 0, size, size)
        d.draw(canvas)
        val guide = Paint().apply {
            style = Paint.Style.STROKE
            color = Color.argb(90, 255, 255, 255)
            strokeWidth = 1f
        }
        canvas.drawRect(size * 18f / 108f, size * 18f / 108f, size * 90f / 108f, size * 90f / 108f, guide)
        File(dir(), "icon_unmasked_432.png").outputStream()
            .use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}
