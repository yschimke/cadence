package ee.schimke.cadence.podcasts

@OptIn(ExperimentalWasmJsInterop::class)
private fun cryptoRandomHex(size: Int): String =
  js(
    """{
    const a = new Uint8Array(size);
    crypto.getRandomValues(a);
    let out = '';
    for (let i = 0; i < a.length; i++) out += a[i].toString(16).padStart(2, '0');
    return out;
  }""",
  )

internal actual fun secureRandomBytes(size: Int): ByteArray {
  val hex = cryptoRandomHex(size)
  return ByteArray(size) { i -> hex.substring(i * 2, i * 2 + 2).toInt(16).toByte() }
}
