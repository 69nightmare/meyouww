package com.meyouww.app

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class UpdateCheckTest {
    @Test
    fun comparesVersionsNumerically() {
        assertThat(isNewer("v0.11.1", "0.11.0-debug")).isTrue()
        assertThat(isNewer("v0.11.0", "0.11.0-debug")).isFalse()
        assertThat(isNewer("v0.12.0", "0.11.9")).isTrue()
        assertThat(isNewer("v0.9.10", "0.10.0")).isFalse()
        assertThat(isNewer("v1.0", "0.99.99")).isTrue()
    }

    @Test
    fun onlyMeyouwwsOwnReleaseFilesAreFetched() {
        assertThat(isReleaseFile("https://github.com/69nightmare/meyouww/releases/download/v0.43.0/meyouww-v0.43.0.apk")).isTrue()
        listOf(
            null, "", "http://github.com/69nightmare/meyouww/releases/download/v0.43.0/a.apk",
            "https://github.com/someone/meyouww/releases/download/v0.43.0/a.apk", "https://github.com.evil.example/69nightmare/meyouww/releases/download/v1/a.apk",
            "https://github.com/69nightmare/meyouww/releases/download/v1/../../../../../other/repo/releases/download/v1/a.apk",
        ).forEach { assertThat(isReleaseFile(it)).isFalse() }
    }

    @Test
    fun theChecksumIsTheFirstWord() {
        val sum = "ab".repeat(32)
        assertThat(checksumIn("$sum  meyouww-v0.43.0.apk\n")).isEqualTo(sum)
        assertThat(checksumIn(sum.uppercase())).isEqualTo(sum)
        listOf(null, "", "not a sum", sum.dropLast(1), sum + "0").forEach { assertThat(checksumIn(it)).isNull() }
    }
}
