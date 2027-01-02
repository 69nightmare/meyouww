package com.meyouww.core.designsystem

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.unit.Velocity
import com.google.common.truth.Truth.assertThat
import com.meyouww.core.designsystem.component.EndsHere
import kotlinx.coroutines.runBlocking
import org.junit.Test

class RisingSheetTest {
    @Test
    fun `a swipe past the end stays in the list, and the sheet where it is`() = runBlocking {
        assertThat(EndsHere.onPostScroll(Offset.Zero, Offset(3f, -40f), NestedScrollSource.UserInput)).isEqualTo(Offset(0f, -40f))
        assertThat(EndsHere.onPostFling(Velocity.Zero, Velocity(0f, -9000f))).isEqualTo(Velocity(0f, -9000f))
    }

    @Test
    fun `pulling down from the top still takes the sheet away`() = runBlocking {
        assertThat(EndsHere.onPostScroll(Offset.Zero, Offset(0f, 40f), NestedScrollSource.UserInput)).isEqualTo(Offset.Zero)
        assertThat(EndsHere.onPostFling(Velocity.Zero, Velocity(0f, 9000f))).isEqualTo(Velocity.Zero)
    }
}
