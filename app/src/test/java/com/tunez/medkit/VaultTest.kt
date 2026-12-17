package com.tunez.medkit

import org.junit.Assert.*
import org.junit.Test

class VaultTest {
    @Test
    fun integrity() {
        val key = "testing password".toCharArray()
        val bytes = "example".toByteArray()
        val encrypted = Vault.seal(key, bytes)
        assertArrayEquals(bytes, Vault.unseal(key, encrypted))
        assertTrue(runCatching { Vault.unseal("not correct".toCharArray(), encrypted) }.isFailure)
        encrypted[36]++
        assertTrue(runCatching { Vault.unseal(key, encrypted) }.isFailure)
    }
}
