package com.kitwlshcom.kdailyutil

import com.kitwlshcom.kdailyutil.data.CustomQuizDeletion
import com.kitwlshcom.kdailyutil.data.model.QuizQuestion
import com.kitwlshcom.kdailyutil.data.model.QuizType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CustomQuizDeletionTest {

    private fun q(id: Int, cat: String = "내 분야") =
        QuizQuestion(id = id, type = QuizType.SUBJECTIVE, category = cat, question = "문제$id", answer = "답", explanation = "해설")

    private val list = listOf(q(1), q(2), q(3))

    @Test fun `지금 보던 문제를 지우면 다음 문제가 같은 자리에 온다`() {
        val r = CustomQuizDeletion.afterRemove(list, 0, q(1))
        assertEquals(listOf(2, 3), r.questions.map { it.id })
        assertEquals(0, r.nextIndex)
        assertTrue(r.currentRemoved)
    }

    @Test fun `마지막 문제를 지우면 끝이다`() {
        val r = CustomQuizDeletion.afterRemove(list, 2, q(3))
        assertNull(r.nextIndex)
        assertTrue(r.currentRemoved)
    }

    @Test fun `하나뿐인 문제를 지우면 목록이 비고 끝이다`() {
        val r = CustomQuizDeletion.afterRemove(listOf(q(1)), 0, q(1))
        assertTrue(r.questions.isEmpty())
        assertNull(r.nextIndex)
    }

    @Test fun `앞쪽 문제를 지우면 보던 문제가 한 칸 당겨진다`() {
        val r = CustomQuizDeletion.afterRemove(list, 2, q(1))
        assertEquals(1, r.nextIndex)
        assertEquals(3, r.questions[r.nextIndex!!].id)
        assertFalse(r.currentRemoved)
    }

    @Test fun `뒤쪽 문제를 지우면 보던 자리 그대로`() {
        val r = CustomQuizDeletion.afterRemove(list, 0, q(3))
        assertEquals(0, r.nextIndex)
        assertFalse(r.currentRemoved)
    }

    @Test fun `목록에 없는 문제면 아무것도 바뀌지 않는다`() {
        val r = CustomQuizDeletion.afterRemove(list, 1, q(9))
        assertEquals(list, r.questions)
        assertEquals(1, r.nextIndex)
        assertFalse(r.currentRemoved)
    }

    @Test fun `id가 같아도 분야가 다르면 다른 문제다`() {
        val mixed = listOf(q(1, "가"), q(1, "나"))
        assertEquals(listOf("가"), CustomQuizDeletion.without(mixed, q(1, "나")).map { it.category })
        val r = CustomQuizDeletion.afterRemove(mixed, 0, q(1, "나"))
        assertEquals(0, r.nextIndex)
        assertFalse(r.currentRemoved)
    }
}
