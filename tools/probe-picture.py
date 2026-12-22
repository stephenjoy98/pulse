"""Temporary: the battery's colours from a small picture instead of a gradient."""
import re, sys
p = sys.argv[1]
s = open(p).read()
new = '''fun levelBrush(low: Float, high: Float): Brush = object : androidx.compose.ui.graphics.ShaderBrush() {
    override fun createShader(size: androidx.compose.ui.geometry.Size): android.graphics.Shader {
        val h = maxOf(1, (low - high).toInt())
        val pixels = IntArray(h) { y -> levelColour(100.0 * (h - y - 0.5) / h).let { c -> android.graphics.Color.rgb(c.red, c.green, c.blue) } }
        val picture = android.graphics.Bitmap.createBitmap(pixels, 1, h, android.graphics.Bitmap.Config.ARGB_8888)
        return android.graphics.BitmapShader(picture, android.graphics.Shader.TileMode.CLAMP, android.graphics.Shader.TileMode.CLAMP)
            .apply { setLocalMatrix(android.graphics.Matrix().apply { setTranslate(0f, high) }) }
    }
}
'''
s, n = re.subn(r"^fun levelBrush.*\n", lambda m: new, s, flags=re.M)
assert n == 1
open(p, "w").write(s)
