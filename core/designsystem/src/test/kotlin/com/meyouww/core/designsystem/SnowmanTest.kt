package com.meyouww.core.designsystem

import androidx.compose.ui.geometry.Offset
import com.google.common.truth.Truth.assertThat
import com.meyouww.core.designsystem.component.BALL_MAX
import com.meyouww.core.designsystem.component.BALL_MIN
import com.meyouww.core.designsystem.component.Flight
import com.meyouww.core.designsystem.component.Pile
import com.meyouww.core.designsystem.component.Rolling
import com.meyouww.core.designsystem.component.SnowHat
import com.meyouww.core.designsystem.component.SnowScarf
import com.meyouww.core.designsystem.component.Snowman
import com.meyouww.core.designsystem.component.Standing
import com.meyouww.core.designsystem.component.settled
import com.meyouww.core.designsystem.component.with
import org.junit.Test

class SnowmanTest {
    @Test
    fun `the snow of one card makes a ball, and it never grows too big`() {
        val pile = Pile(7, 13f).apply { fit(350f) }
        val ball = Rolling()
        for (x in 0..34) {
            ball.add(pile.wipe(x * 10f, x * 10f + 10f))
            ball.roll(10f)
        }
        assertThat(ball.r).isGreaterThan(15f)
        assertThat(ball.r).isLessThan(24f)
        assertThat(ball.turn).isGreaterThan(6f)
        // A crumb is not a ball yet.
        assertThat(Rolling().apply { add(3f) }.big).isFalse()
        repeat(50) { ball.add(40f) }
        assertThat(ball.r).isEqualTo(BALL_MAX)
    }

    @Test
    fun `three balls make a snowman, the biggest below, and more snow makes him rounder`() {
        val man = Snowman().with(12f).with(26f).with(18f)
        assertThat(man.done).isTrue()
        assertThat(man.balls).containsExactly(26f, 18f, 12f).inOrder()
        assertThat(man.radii).isInStrictOrder(compareByDescending<Float> { it })
        assertThat(man.heights).isInStrictOrder()
        // Each one rests on the one below: they overlap, but not by much.
        for (i in 0..1) assertThat(man.heights[i + 1] - man.heights[i]).isWithin(0.01f).of((man.radii[i] + man.radii[i + 1]) * 0.8f)
        var fat = man
        repeat(30) { fat = fat.with(20f) }
        assertThat(fat.balls).hasSize(3)
        assertThat(fat.balls.all { it > BALL_MAX - 0.6f && it <= BALL_MAX }).isTrue()
        assertThat(fat.with(20f)).isEqualTo(fat)
        assertThat(Snowman().with(1f).balls).containsExactly(BALL_MIN)
    }

    @Test
    fun `a ball let go drops with one hop, and has no way to go on the edge it was rolled on`() {
        val way = Flight(Offset(300f, 200f), Offset(166f, 700f), 20f, 1f, 0L)
        assertThat(way.at(0f)).isEqualTo(Offset(300f, 200f))
        assertThat(way.at(1f).x).isWithin(0.01f).of(166f)
        assertThat(way.at(1f).y).isWithin(0.01f).of(700f)
        val ys = (0..50).map { way.at(it / 50f).y }
        assertThat(ys.max()).isAtMost(700.01f)
        assertThat(ys.drop(33).min()).isLessThan(685f)
        // To the left it turns to the left.
        assertThat(way.turnAt(1f)).isLessThan(way.turnAt(0f))
        val near = Flight(Offset(300f, 200f), Offset(300f, 204f), 20f, 1f, 0L)
        assertThat(near.seconds).isLessThan(way.seconds / 2)
        assertThat((0..50).minOf { near.at(it / 50f).y }).isGreaterThan(195f)
    }

    @Test
    fun `there can be a snowman on every edge, and each is his own`() {
        val men = emptyList<Standing>().with("home#1", 40f, 20f, 0).with("chat#0", 90f, 12f, 5).with("home#1", 200f, 24f, 9)
        assertThat(men.map { it.place }).containsExactly("home#1", "chat#0").inOrder()
        // The next ball goes to him, wherever on the edge it was rolled.
        assertThat(men[0].x).isEqualTo(40f)
        assertThat(men[0].man.balls).containsExactly(24f, 20f).inOrder()
        // Before he has a belly he keeps quiet, and a forgotten ball melts.
        assertThat(men.map { it.man.secret }).containsExactly(false, true).inOrder()
        assertThat(men.settled(13 * 3_600_000L).map { it.place }).containsExactly("home#1")
        var many = men
        repeat(20) { many = many.with("page#$it", 50f, 20f, 10) }
        assertThat(many).hasSize(12)
        assertThat(many.last().place).isEqualTo("page#19")
    }

    @Test
    fun `they are there after a restart, and nonsense in the file is not`() {
        val man = Standing("3f#2", 120.5f, Snowman(listOf(30f, 20f, 12f), SnowHat.Santa, SnowScarf.Green), 77)
        assertThat(Standing.of(man.line())).isEqualTo(man)
        for (line in listOf("", "a|b", "x|1|2|TopHat|Pink", "x|1||TopHat|Pink|3", "x|NaN|20|TopHat|Pink|3", "x|1|20|Crown|Pink|3")) assertThat(Standing.of(line)).isNull()
    }
}
