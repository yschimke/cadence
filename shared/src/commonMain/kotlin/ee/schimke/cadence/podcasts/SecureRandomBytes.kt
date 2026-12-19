package ee.schimke.cadence.podcasts

/** Returns [size] cryptographically random bytes from the platform CSPRNG. */
internal expect fun secureRandomBytes(size: Int): ByteArray
