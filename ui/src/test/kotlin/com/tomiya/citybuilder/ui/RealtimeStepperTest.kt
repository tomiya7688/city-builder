package com.tomiya.citybuilder.ui

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test

// 経過時間から歩数への変換を確かめる
/*
{
  "責務": {
    "RealtimeStepperTest": "一歩の長さに合わせて、経過時間から進める歩数を求める処理を確かめる"
  }
}
*/
final class RealtimeStepperTest {

    // 端数は次のフレームへ持ち越され、一歩に届いた時にだけ歩数になることを確かめる
    /*
    {
      "責務": {
        "carriesRemainderUntilAFullStep": "端数を次のフレームに持ち越し、一歩分たまってから進むことを確かめる"
      }
    }
    */
    @Test
    fun carriesRemainderUntilAFullStep() {
        val stepper = RealtimeStepper(stepMillis = 1000L)
        assertEquals(0L, stepper.add(600L))
        assertEquals(1L, stepper.add(600L))
        assertEquals(0L, stepper.add(300L))
    }

    // 一フレームの歩数は上限で止まり、上限を超えた分は捨てられることを確かめる
    /*
    {
      "責務": {
        "capsStepsAndDropsExcess": "一フレームの歩数に上限があり、超えた分は捨てることを確かめる"
      }
    }
    */
    @Test
    fun capsStepsAndDropsExcess() {
        val stepper = RealtimeStepper(stepMillis = 10L, maxStepsPerFrame = 5L)
        assertEquals(5L, stepper.add(1000L))
        assertEquals(0L, stepper.add(0L))
    }

    // 不正な値は拒否されることを確かめる
    /*
    {
      "責務": {
        "rejectsInvalidValues": "一歩の長さと経過時間の不正な値を拒否することを確かめる"
      }
    }
    */
    @Test
    fun rejectsInvalidValues() {
        assertThrows(IllegalArgumentException::class.java) { RealtimeStepper(stepMillis = 0L) }
        assertThrows(IllegalArgumentException::class.java) { RealtimeStepper(stepMillis = 10L).add(-1L) }
    }
}
