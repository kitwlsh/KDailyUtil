package com.kitwlshcom.kdailyutil.data

import com.kitwlshcom.kdailyutil.data.model.QuizQuestion

/**
 * «내 퀴즈»에서 **문제 하나만** 지웠을 때 풀이 화면이 어디로 가야 하는지 정한다(2026-12-03).
 *
 * 그전에는 분야(카테고리)를 **통째로**만 지울 수 있었다 — 한 문제가 틀렸는데 지우려면
 * 그 분야의 문제를 전부 잃어야 했다. 고치기(✏️)는 07-03부터 있었다.
 *
 * 순수 계산이라 화면·파일 없이 테스트한다. 같은 문제인지는 **id와 분야 둘 다**로 본다
 * (id는 `abs((분야+문제).hashCode())`라 다른 분야끼리 우연히 겹칠 수 있다).
 */
object CustomQuizDeletion {

    /** 남은 문제 목록에서 [removed]를 뺀 것. 저장 파일에도 같은 규칙을 쓴다. */
    fun without(list: List<QuizQuestion>, removed: QuizQuestion): List<QuizQuestion> =
        list.filterNot { it.id == removed.id && it.category == removed.category }

    /**
     * @property questions 지운 뒤의 풀이 목록
     * @property nextIndex 다음에 보여 줄 문제 번호. **null = 더 풀 문제가 없다**
     * @property currentRemoved 지금 화면에 떠 있던 문제를 지웠는가(그러면 «다음 문제»로 넘어가야 한다)
     */
    data class Result(
        val questions: List<QuizQuestion>,
        val nextIndex: Int?,
        val currentRemoved: Boolean
    )

    fun afterRemove(questions: List<QuizQuestion>, currentIndex: Int, removed: QuizQuestion): Result {
        val at = questions.indexOfFirst { it.id == removed.id && it.category == removed.category }
        if (at < 0) return Result(questions, currentIndex, currentRemoved = false)

        val left = questions.toMutableList().apply { removeAt(at) }
        return when {
            // 앞쪽 문제를 지웠다 → 지금 보던 문제가 한 칸 당겨진다
            at < currentIndex -> Result(left, currentIndex - 1, currentRemoved = false)
            // 뒤쪽 문제를 지웠다 → 그대로
            at > currentIndex -> Result(left, currentIndex, currentRemoved = false)
            // 지금 보던 문제를 지웠다 → 그 자리에 다음 문제가 들어온다. 마지막이었다면 끝
            else -> Result(left, if (currentIndex < left.size) currentIndex else null, currentRemoved = true)
        }
    }
}
