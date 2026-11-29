/**
 * DueTaskSummaryTest.java
 * DueTaskSummary（メインメニューの期限切れ・期限が近いタスク）のテスト
 */
package model;

import static org.junit.jupiter.api.Assertions.*;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.stream.Collectors;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class DueTaskSummaryTest {

	private static int nextId = 1;

	/** 今日から days 日後が期限のタスクを作る（マイナスなら過去） */
	private static Task task(String title, int days, boolean completed) {
		LocalDate deadline = LocalDate.now(ZoneId.systemDefault()).plusDays(days);
		Date date = Date.from(deadline.atStartOfDay(ZoneId.systemDefault()).toInstant());
		return new Task(nextId++, "user", title, "", date, "middle", completed);
	}

	private static String titles(List<Task> tasks) {
		return tasks.stream().map(Task::getTitle).collect(Collectors.joining(","));
	}

	@Test
	@DisplayName("期限切れ（今日より前）と、期限が近い（今日〜3日後）に分ける")
	void split() {
		DueTaskSummary s = new DueTaskSummary(List.of(
				task("4日後", 4, false), task("3日後", 3, false), task("今日", 0, false),
				task("昨日", -1, false), task("10日前", -10, false)));
		assertEquals("10日前,昨日", titles(s.getOverdue()));
		assertEquals("今日,3日後", titles(s.getDueSoon()));
		assertEquals(2, s.getOverdueCount());
		assertEquals(2, s.getDueSoonCount());
		assertFalse(s.isNothingDue());
	}

	@Test
	@DisplayName("完了したタスクは、どちらにも入れない")
	void completed() {
		DueTaskSummary s = new DueTaskSummary(List.of(task("完了・昨日", -1, true), task("完了・今日", 0, true)));
		assertTrue(s.isNothingDue());
	}

	@Test
	@DisplayName("それぞれ5件まで表示し、残りは件数で示す")
	void maxShown() {
		List<Task> tasks = new ArrayList<>();
		for (int i = 7; i >= 1; i--) {
			tasks.add(task("超過" + i, -i, false));
		}
		DueTaskSummary s = new DueTaskSummary(tasks);
		assertEquals("超過7,超過6,超過5,超過4,超過3", titles(s.getOverdue()));
		assertEquals(7, s.getOverdueCount());
		assertEquals(2, s.getOverdueHidden());
		assertEquals(0, s.getDueSoonHidden());
	}

	@Test
	@DisplayName("同じ期限なら、登録した順（タスクID順）")
	void sameDeadline() {
		Task first = task("先", 1, false);
		Task second = task("後", 1, false);
		DueTaskSummary s = new DueTaskSummary(List.of(second, first));
		assertEquals("先,後", titles(s.getDueSoon()));
	}

	@Test
	@DisplayName("タスクが無ければ空")
	void empty() {
		DueTaskSummary s = new DueTaskSummary(List.of());
		assertTrue(s.isNothingDue());
		assertEquals(3, s.getSoonDays());
	}
}
